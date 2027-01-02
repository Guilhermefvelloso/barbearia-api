import { api } from './api.js';
import { DESENHOS, icone, mexer, sugerirDesenho } from './desenhos.js';
import { mostrarFechamento } from './fechamento.js';
import {
  aoVoltar, avisar, botao, calar, carregar, comTeclado, conferirNome, confirmar, criar, duracao, emTrechos,
  guardarFormulario, listaVazia, mostrarErros, mostrarEstado, ocupar, preco, retirar,
} from './interface.js';
import { atualizarLinhas, fechar, substituir, trocarLinha } from './movimento.js';
import { comMaiuscula, DIAS_DA_SEMANA, expediente, fazOsDois, fazTudo, juntar } from './regras.js';

// Como os barbeiros que já estavam cadastrados quando os dias passaram a existir
const DIAS_DE_COSTUME = DIAS_DA_SEMANA.map(([dia]) => dia).filter((dia) => dia !== 'DOMINGO');

// O que a API respondeu por último. Cada lista precisa da outra: os barbeiros mostram os serviços que fazem,
// e os serviços avisam quando ninguém faz.
let dados = { barbeiros: [], servicos: [] };

const cadastros = [
  prepararCadastro('barbeiro', {
    ativos: () => dados.barbeiros,
    desativados: () => dados.barbeirosDesativados,
    cadastrar: api.cadastrarBarbeiro,
    editar: api.editarBarbeiro,
    desativar: api.desativarBarbeiro,
    reativar: api.reativarBarbeiro,
    resumo: (barbeiro) => [
      criar('b', {}, barbeiro.nome),
      emTrechos(expediente(barbeiro)),
    ],
    extra: (barbeiro) => (barbeiro.servicos.length
      ? criar('p', {}, `Faz ${descreverServicos(barbeiro)}`)
      : alerta('Não faz nenhum serviço ativo, então não aparece em Agendar.')),
    ler: (campos) => ({
      nome: campos.get('nome').trim(),
      inicioExpediente: campos.get('inicioExpediente'),
      fimExpediente: campos.get('fimExpediente'),
      dias: campos.getAll('dias'),
      servicoIds: campos.getAll('servicoIds').map(Number),
    }),
    conferir: ({ nome, inicioExpediente, fimExpediente, dias, servicoIds }) => ({
      nome: conferirNome(nome),
      inicioExpediente: inicioExpediente ? '' : 'Informe o início do expediente',
      fimExpediente: !fimExpediente ? 'Informe o fim do expediente'
        : inicioExpediente && fimExpediente <= inicioExpediente ? 'O fim precisa ser depois do início' : '',
      dias: dias.length ? '' : 'Escolha pelo menos um dia',
      servicoIds: servicoIds.length ? '' : 'Escolha pelo menos um serviço',
    }),
    preencher({ elements: campos }, barbeiro) {
      campos.inicioExpediente.value = barbeiro.inicioExpediente;
      campos.fimExpediente.value = barbeiro.fimExpediente;
    },
    aoPreparar: prepararDias,
    aoMostrar: (formulario, barbeiro) => mostrarServicosParaMarcar(formulario, barbeiro?.servicos.filter(({ incluido }) => !incluido).map(({ id }) => id)),
    carregando: 'Carregando os barbeiros…',
    falha: 'Não deu para mostrar os barbeiros.',
    vazia: ['jaleco', 'Nenhum barbeiro cadastrado. Adicione o primeiro para começar a receber agendamentos.'],
    aoDesativar: 'O barbeiro deixa de aparecer em Agendar. Os agendamentos já feitos continuam valendo e aparecem na Agenda, onde dá para cancelar. Para voltar atrás, use Reativar, em Desativados.',
  }),
  prepararCadastro('servico', {
    ativos: () => dados.servicos,
    desativados: () => dados.servicosDesativados,
    cadastrar: api.cadastrarServico,
    editar: api.editarServico,
    desativar: api.desativarServico,
    reativar: api.reativarServico,
    desenho: ({ desenho }) => icone(desenho),
    resumo: (servico) => [
      criar('b', {}, servico.nome),
      criar('span', {}, duracao(servico.duracaoMinutos)),
    ],
    valor: (servico) => criar('span', { class: 'cadastrado-preco' }, preco(servico.preco)),
    extra: ({ id }) => !alguemFaz(id) && alerta('Nenhum barbeiro faz este serviço, então não dá para agendar.'),
    ler: (campos) => ({
      nome: campos.get('nome').trim(),
      duracaoMinutos: Number(campos.get('duracaoMinutos')),
      preco: lerPreco(campos.get('preco')),
      desenho: campos.get('desenho'),
    }),
    conferir: ({ nome, duracaoMinutos, preco: valor }) => ({
      nome: conferirNome(nome),
      duracaoMinutos: Number.isInteger(duracaoMinutos) && duracaoMinutos >= 5 && duracaoMinutos <= 480 ? '' : 'Use um número inteiro de 5 a 480',
      preco: Number.isNaN(valor) ? 'Informe o preço, como 45,00' : '',
    }),
    preencher({ elements: campos }, servico) {
      campos.duracaoMinutos.value = servico.duracaoMinutos;
      campos.preco.value = servico.preco.toFixed(2).replace('.', ',');
    },
    aoPreparar: prepararDesenhos,
    carregando: 'Carregando os serviços…',
    falha: 'Não deu para mostrar os serviços.',
    vazia: ['tesoura', 'Nenhum serviço cadastrado. Adicione o primeiro para começar a receber agendamentos.'],
    aoDesativar: 'O serviço deixa de aparecer no site. Os agendamentos já feitos continuam valendo. Para voltar atrás, use Reativar, em Desativados.',
  }),
];

listar();
aoVoltar(listar);

/** Busca tudo de novo e mexe só no que mudou. O que já está na tela fica até a resposta chegar. */
function listar({ mostrarEspera = false } = {}) {
  const tudo = Promise.all([api.barbeiros(), api.barbeirosDesativados(), api.servicos(), api.servicosDesativados()])
    .then(([barbeiros, barbeirosDesativados, servicos, servicosDesativados]) =>
      ({ barbeiros, barbeirosDesativados, servicos, servicosDesativados }));
  cadastros.forEach(({ opcoes, estado, lista, mostrar }) => carregar(estado, {
    texto: opcoes.carregando,
    falha: opcoes.falha,
    manter: lista.childElementCount > 0 && !mostrarEspera,
    buscar: () => tudo,
    acoes: () => [botao('Tentar de novo', () => listar({ mostrarEspera: true }))],
    mostrar(resposta) {
      dados = resposta;
      estado.replaceChildren();
      mostrar();
    },
  }));
  // Mudar os dias de um barbeiro pode deixar alguém marcado num dia em que ele não atende mais
  tudo.then(({ barbeiros }) => mostrarFechamento(barbeiros), () => {});
}

/** "todos os serviços" ou "Barba e Corte, com Corte e barba incluído" */
function descreverServicos(barbeiro) {
  if (fazTudo(barbeiro, dados.servicos)) return 'todos os serviços';
  const nomes = (incluidos) => barbeiro.servicos.filter(({ incluido }) => incluido === incluidos).map(({ nome }) => nome);
  const [marcados, incluidos] = [nomes(false), nomes(true)];
  return juntar(marcados) + (incluidos.length ? `, com ${juntar(incluidos)} ${incluidos.length > 1 ? 'incluídos' : 'incluído'}` : '');
}

const alguemFaz = (servicoId) => dados.barbeiros.some(({ servicos }) => servicos.some(({ id }) => id === servicoId));

function alerta(texto) {
  return criar('p', { class: 'cadastrado-alerta' }, texto);
}

/** Aceita 45, 45,00, 45.50 e 1.200,00. Qualquer outra coisa vira NaN. */
function lerPreco(texto) {
  const limpo = texto.replace(/R\$|\s/g, '');
  const numero = limpo.includes(',')
    ? limpo.replaceAll('.', '').replace(',', '.')
    : limpo.replace(/\.(?=\d{3}(\.|$))/g, '');
  return /^\d+(\.\d{1,2})?$/.test(numero) ? Number(numero) : NaN;
}

/** Barbeiros e serviços funcionam igual: um formulário guardado, a lista com Editar e, embaixo, os desativados. */
function prepararCadastro(tipo, opcoes) {
  const formulario = document.querySelector(`[data-form="${tipo}"]`);
  const modelo = formulario.cloneNode(true);
  const lista = document.querySelector(`[data-lista="${tipo}"]`);
  const estado = criar('div');
  lista.before(estado);
  const { abrir, concluir, botaoDeAbrir } = guardarFormulario(formulario);

  // ---------- Linhas ----------

  function linha(item, texto, aoClicar, extra) {
    // A versão diz se a linha da tela já mostra estes dados
    return criar('li', { class: 'cadastrado', 'data-id': item.id, 'data-versao': JSON.stringify([item, extra?.textContent]), 'data-mexe': Boolean(opcoes.desenho) },
      opcoes.desenho?.(item),
      criar('div', { class: 'cadastrado-dados' }, opcoes.resumo(item), extra),
      opcoes.valor?.(item),
      criar('button', {
        type: 'button',
        class: 'botao-texto',
        'aria-label': `${texto} ${item.nome}`,
        onclick: ({ target }) => aoClicar(item, target.closest('li')),
      }, texto));
  }

  const linhaAtiva = (item) => linha(item, 'Editar', abrirEdicao, opcoes.extra(item));
  const linhaDesativada = (item) => linha(item, 'Reativar', reativar);

  function mostrar() {
    [formulario, ...lista.querySelectorAll('form')].forEach((aberto) => opcoes.aoMostrar?.(aberto));
    mostrarAtivos(opcoes.ativos());
    mostrarDesativados(opcoes.desativados());
  }

  function mostrarAtivos(itens) {
    if (!itens.length) {
      if (!lista.querySelector('.estado-vazio:not(.saiu)')) substituir(lista, listaVazia(...opcoes.vazia));
      return;
    }
    const linhas = itens.map(linhaAtiva);
    const atual = lista.querySelector('.cadastrados:not(.saiu)');
    if (atual) {
      atualizarLinhas(atual, linhas);
      return;
    }
    // O primeiro cadastro toma o lugar do desenho e também chega em destaque
    const eraVazia = lista.querySelector('.estado-vazio');
    linhas.forEach((nova) => nova.classList.toggle('nova', Boolean(eraVazia)));
    substituir(lista, criar('ul', { class: 'cadastrados entra' }, linhas));
  }

  /** Os desativados ficam recolhidos embaixo da lista. Sem nenhum, a parte inteira sai. */
  function mostrarDesativados(itens) {
    let parte = lista.parentElement.querySelector('.desativados:not(.saiu)');
    if (!itens.length) {
      if (parte) fechar(parte);
      return;
    }
    if (!parte) {
      parte = criar('details', { class: 'desativados' }, criar('summary'), criar('ul', { class: 'cadastrados' }));
      lista.after(parte);
    }
    parte.querySelector('summary').textContent = `Desativados (${itens.length})`;
    atualizarLinhas(parte.querySelector('ul'), itens.map(linhaDesativada));
  }

  // ---------- Adicionar ----------

  opcoes.aoPreparar?.(formulario);
  aoEnviar(formulario, 'Adicionando…', opcoes.cadastrar, (novo) => {
    concluir();
    avisar(`Cadastro feito: ${novo.nome}.`);
    listar();
  });

  function aoEnviar(origem, texto, enviar, aoDarCerto) {
    const aviso = origem.querySelector('[data-aviso]');
    origem.addEventListener('submit', (evento) => {
      evento.preventDefault();
      aviso.replaceChildren();
      const preenchido = opcoes.ler(new FormData(origem));
      if (mostrarErros(origem, opcoes.conferir(preenchido))) return;

      ocupar(origem.querySelector('[type="submit"]'), texto, async () => {
        let resposta;
        try {
          resposta = await enviar(preenchido);
        } catch (erro) {
          if (!mostrarErros(origem, erro.campos)) {
            mostrarEstado(aviso, 'erro', erro.message);
          }
          // Um serviço pode ter sido desativado em outra tela: as opções se atualizam
          if ([404, 422].includes(erro.status)) listar();
          return;
        }
        aoDarCerto(resposta);
      });
    });
  }

  // ---------- Editar ----------

  /** A linha vira um formulário igual ao de cadastro, já preenchido. */
  function abrirEdicao({ id }, atual) {
    const item = opcoes.ativos().find((ativo) => ativo.id === id);
    const edicao = formularioDeEdicao(item);
    const aberta = criar('li', { class: 'cadastrado editando', 'data-id': id }, edicao);
    const voltar = (nova) => {
      trocarLinha(aberta, nova);
      nova.querySelector('button').focus();
    };
    const cancelar = () => voltar(linhaAtiva(opcoes.ativos().find((ativo) => ativo.id === id) ?? item));

    const botaoCancelar = botao('Cancelar', cancelar);
    const botaoDesativar = botao('Desativar', () => desativar(item, aberta), 'botao-texto desativar');
    botaoDesativar.setAttribute('aria-label', `Desativar ${item.nome}`);
    edicao.querySelector('[type="submit"]').after(botaoCancelar, botaoDesativar);
    edicao.addEventListener('keydown', ({ key }) => key === 'Escape' && !botaoCancelar.disabled && cancelar());
    aoEnviar(edicao, 'Salvando…', async (preenchido) => {
      // Cancelar no meio do caminho não desfaria o que já foi enviado
      botaoCancelar.disabled = botaoDesativar.disabled = true;
      try {
        return await opcoes.editar(id, preenchido);
      } finally {
        botaoCancelar.disabled = botaoDesativar.disabled = false;
      }
    }, (salvo) => {
      const nova = linhaAtiva(salvo);
      nova.classList.add('nova');
      voltar(nova);
      avisar(`Alterações salvas: ${salvo.nome}.`);
      listar();
    });

    calar();
    trocarLinha(atual, aberta);
    (comTeclado() ? edicao.elements.nome : edicao).focus();
  }

  function formularioDeEdicao(item) {
    const edicao = modelo.cloneNode(true);
    const sufixo = `-${item.id}`;
    edicao.removeAttribute('data-form');
    edicao.hidden = false;
    edicao.setAttribute('aria-label', `Editar ${item.nome}`);
    edicao.tabIndex = -1;
    // Cada campo precisa de um id só dele na página
    edicao.querySelectorAll('[id]').forEach((elemento) => { elemento.id += sufixo; });
    edicao.querySelectorAll('[for]').forEach((rotulo) => { rotulo.htmlFor += sufixo; });
    edicao.querySelectorAll('[aria-describedby]').forEach((campo) =>
      campo.setAttribute('aria-describedby', campo.getAttribute('aria-describedby') + sufixo));
    edicao.querySelector('[type="submit"]').textContent = 'Salvar';
    edicao.querySelector('.cadastro-fim').prepend(criar('p', { class: 'campo-dica' }, 'O que já está agendado não muda.'));

    edicao.elements.nome.value = item.nome;
    opcoes.preencher(edicao, item);
    opcoes.aoPreparar?.(edicao, item);
    opcoes.aoMostrar?.(edicao, item);
    return edicao;
  }

  // ---------- Desativar e reativar ----------

  async function desativar({ id, nome }, linhaDele) {
    const certeza = await confirmar({
      titulo: `Desativar ${nome}?`,
      texto: opcoes.aoDesativar,
      acao: 'Desativar',
      voltar: 'Manter ativo',
    });
    if (!certeza) return;
    try {
      await retirar(linhaDele, () => opcoes.desativar(id));
      fechar(linhaDele);
      avisar(`Cadastro desativado: ${nome}.`);
      // O botão clicado some
      botaoDeAbrir.focus({ preventScroll: true });
    } catch (erro) {
      avisar(`Não deu para desativar ${nome}. ${erro.message}`, 'erro');
    }
    listar();
  }

  async function reativar({ id, nome }, linhaDele) {
    try {
      await retirar(linhaDele, () => opcoes.reativar(id));
      fechar(linhaDele);
      avisar(`Cadastro reativado: ${nome}.`);
    } catch (erro) {
      avisar(`Não deu para reativar ${nome}. ${erro.message}`, 'erro');
    }
    listar();
  }

  return { opcoes, estado, lista, mostrar, abrir };
}

// ---------- Dias e serviços do barbeiro ----------

function prepararDias(formulario, barbeiro) {
  const marcados = barbeiro?.dias ?? DIAS_DE_COSTUME;
  formulario.querySelector('[data-dias]').replaceChildren(...DIAS_DA_SEMANA.map(([dia, nome]) => criar('label', { class: 'opcao' },
    criar('input', { type: 'checkbox', name: 'dias', value: dia, checked: marcados.includes(dia), 'aria-label': comMaiuscula(nome) }),
    criar('span', {}, comMaiuscula(nome.slice(0, 3))))));
}

/** Um botão de marcar para cada serviço ativo. Se a lista mudou, o que já estava marcado continua. */
function mostrarServicosParaMarcar(formulario, marcados) {
  const alvo = formulario.querySelector('[data-servicos]');
  const versao = JSON.stringify(dados.servicos.map(({ id, nome, desenho }) => [id, nome, desenho]));
  if (alvo.dataset.versao === versao) return;
  alvo.dataset.versao = versao;

  const ids = marcados ?? new FormData(formulario).getAll('servicoIds').map(Number);
  if (!dados.servicos.length) {
    const [, servicos] = cadastros;
    alvo.replaceChildren(
      criar('p', { class: 'campo-dica' }, 'Cadastre um serviço primeiro. Depois ele aparece aqui para marcar.'),
      botao('Cadastrar serviço', () => {
        servicos.abrir();
        document.getElementById('servico-nome').focus();
      }));
    return;
  }
  const opcoes = dados.servicos.map((servico) => {
    const { id, nome, desenho } = servico;
    const marca = criar('input', { type: 'checkbox', name: 'servicoIds', value: id });
    marca.checked = ids.includes(id);
    const nota = criar('small', { hidden: true }, 'Incluído');
    return {
      servico,
      marca,
      nota,
      propria: marca.checked,
      elemento: criar('label', { class: 'opcao com-icone', 'data-mexe': true }, marca, criar('i', { class: 'caixinha' }), icone(desenho), criar('span', {}, nome, nota)),
    };
  });
  alvo.replaceChildren(...opcoes.map(({ elemento }) => elemento));
  incluirOCombo(formulario, opcoes);
}

/**
 * Com Corte e Barba marcados, "Corte e barba" aparece marcado e travado, porque já vem incluído. Ele não vai no envio:
 * só vai o que a pessoa marcou (a `propria`), e é isso que volta se ela desmarcar um dos dois.
 */
function incluirOCombo(formulario, opcoes) {
  const combos = opcoes.filter(({ servico }) => servico.desenho === 'CORTE_E_BARBA');
  const pintar = () => {
    const incluido = fazOsDois(opcoes.filter(({ marca }) => marca.checked).map(({ servico }) => servico));
    combos.forEach((combo) => {
      combo.marca.checked = incluido || combo.propria;
      combo.marca.name = incluido && !combo.propria ? '' : 'servicoIds';
      combo.marca.setAttribute('aria-disabled', String(incluido));
      combo.nota.hidden = !incluido;
    });
  };
  opcoes.forEach((opcao) => {
    opcao.marca.addEventListener('click', (evento) => opcao.marca.getAttribute('aria-disabled') === 'true' && evento.preventDefault());
    opcao.marca.addEventListener('change', () => {
      opcao.propria = opcao.marca.checked;
      pintar();
    });
  });
  // O "reset" avisa antes de limpar os campos
  formulario.addEventListener('reset', () => setTimeout(() => {
    opcoes.forEach((opcao) => { opcao.propria = false; });
    pintar();
  }));
  pintar();
}

// ---------- Desenho do serviço ----------

/** O desenho segue o nome digitado até a pessoa escolher um. Aí vale o dela. */
function prepararDesenhos(formulario, servico) {
  const nome = formulario.elements.nome;
  const legenda = formulario.querySelector('[data-desenho-escolhido]');
  let seguirNome = !servico || servico.desenho === sugerirDesenho(servico.nome);

  formulario.querySelector('[data-desenhos]').replaceChildren(...DESENHOS.map(([id, texto]) => criar('label', { class: 'opcao', title: texto, 'data-mexe': true },
    criar('input', { type: 'radio', name: 'desenho', value: id, 'aria-label': texto }), icone(id))));

  const marcar = (desenho) => {
    formulario.elements.desenho.value = desenho;
    legenda.textContent = DESENHOS.find(([id]) => id === desenho)[1];
  };
  marcar(servico?.desenho ?? sugerirDesenho(nome.value));

  nome.addEventListener('input', () => seguirNome && marcar(sugerirDesenho(nome.value)));
  formulario.addEventListener('change', ({ target }) => {
    if (target.name !== 'desenho') return;
    seguirNome = false;
    marcar(target.value);
    mexer(target.parentElement.querySelector('.icone'));
  });
  // O "reset" avisa antes de limpar os campos
  formulario.addEventListener('reset', () => setTimeout(() => {
    seguirNome = true;
    marcar(sugerirDesenho(nome.value));
  }));
}
