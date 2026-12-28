import { api } from './api.js';
import { foto, icone, mexer, retratar } from './desenhos.js';
import { detalhes, levarCodigo } from './horario.js';
import {
  aoVoltar, avisar, botao, carregar, conferirNome, conferirTelefone, criar, dataExiste, dataPorExtenso, duracao, emTrechos, hoje, hora,
  link, linkDaArea, listaVazia, mascararTelefone, mostrarConteudo, mostrarErros, mostrarEstado, ocupar, preco, somarDias,
} from './interface.js';
import { brilhar, comMovimento, trocarPainel } from './movimento.js';
import { combinam, expediente, juntar, porQueSairam } from './regras.js';

const ETAPAS = ['servico', 'adicionais', 'barbeiro', 'data', 'horario', 'contato', 'confirmacao'];
const DIAS_NA_TELA = 14;

const pagina = document.querySelector('.agendar');
const achar = (seletor) => pagina.querySelector(seletor);
const painelDa = (etapa) => achar(`[data-etapa="${etapa}"]`);
const conteudoDa = (etapa) => painelDa(etapa).querySelector('[data-conteudo]');
const avisoDa = (etapa) => painelDa(etapa).querySelector('[data-aviso]');

const contato = achar('.contato');
const outraData = achar('.outra-data');
const confirmar = achar('[data-confirmar]');

/**
 * O que já foi escolhido. Nome e telefone ficam só aqui, nunca no endereço da página.
 * Em `adicionais`, uma lista vazia é "nenhum". Sem lista, a pessoa ainda não respondeu.
 * O `horario` guarda os serviços para os quais foi conferido. Se eles mudam, é preciso conferir de novo.
 */
let escolha = {};
let atual = null;
// Liga quando a conexão cai no meio da confirmação e não dá para saber se o agendamento foi feito
let semResposta = false;

history.scrollRestoration = 'manual';
comecar();
// As listas são buscadas de novo. O que a pessoa já digitou fica.
aoVoltar(() => !['contato', 'confirmacao', 'pronto'].includes(atual) && desenhar[atual]?.());

/** Quem chega pelo Início já vem com o serviço ou o barbeiro no endereço. Um link também pode trazer o dia e a hora. */
function comecar() {
  const abrindo = achar('[data-abrindo]');
  const params = new URLSearchParams(location.search);
  const buscar = (campo, lista) => (params.has(campo) ? lista() : []);
  const pedido = (campo, itens) => itens.find(({ id }) => String(id) === params.get(campo));

  carregar(abrindo, {
    texto: 'Abrindo o agendamento…',
    falha: 'Não deu para abrir o agendamento.',
    manter: true, // o aviso já vem escrito na página
    buscar: async () => {
      const [todos, barbeiros] = await Promise.all([buscar('servico', api.servicos), buscar('barbeiro', api.barbeiros)]);
      const servico = pedido('servico', todos);
      const adicionais = servico && lerAdicionais(params.get('adicionais'), servico, todos);
      const escolhidos = [servico, ...(adicionais ?? [])].filter(Boolean);
      const barbeiro = pedido('barbeiro', barbeiros.filter((um) => fazTudo(um, escolhidos)));
      const data = dataExiste(params.get('data')) && params.get('data') >= hoje() ? params.get('data') : null;
      const pedida = /^\d\d:\d\d$/.test(params.get('hora')) && params.get('hora');
      // Sem os adicionais no endereço, o horário vale para o serviço, e a etapa deles confere de novo se for preciso
      const conferir = servico && barbeiro && data && pedida;
      const horario = conferir ? await acharHorario(barbeiro, data, pedida, escolhidos) : null;
      return { encontrado: { servico, adicionais, barbeiro, data, horario }, perdida: conferir && !horario && pedida };
    },
    mostrar({ encontrado, perdida }) {
      abrindo.remove();
      escolha = encontrado;
      if (perdida) avisarHorario(`O horário das ${perdida} não está mais livre. Escolha outro.`);
      const pedida = history.state?.etapa;
      irPara(podeIr(pedida) ? pedida : primeiraPendente(), 'replaceState');
    },
  });
}

/** Se algum não existe mais, ou se dois não podem ir juntos, a etapa pergunta de novo. */
function lerAdicionais(texto, servico, todos) {
  if (texto === null) return null;
  const ids = texto.split(',').filter(Boolean);
  const achados = todos.filter((outro) => outro !== servico && ids.includes(String(outro.id)));
  const juntos = [servico, ...achados];
  const combinamTodos = juntos.every((um, i) => juntos.slice(i + 1).every((outro) => combinam(um, outro)));
  return achados.length === ids.length && combinamTodos ? achados : null;
}

const chaveDe = (lista) => lista.map(({ id }) => id).sort().join();

/** O horário livre que começa nessa hora e onde cabem todos os serviços, se houver. */
async function acharHorario(barbeiro, data, pedida, lista) {
  const livres = await api.horariosLivres(barbeiro.id, data, lista);
  const livre = livres.find(({ inicio }) => hora(inicio) === pedida);
  return livre ? { ...livre, para: chaveDe(lista) } : null;
}

const avisarHorario = (texto) => mostrarEstado(avisoDa('horario'), 'aviso', texto);

// ---------- Etapas ----------

function pronta(etapa) {
  if (etapa === 'contato') return Boolean(escolha.nome && escolha.telefone);
  if (etapa === 'horario') return Boolean(escolha.horario) && !precisaConferir();
  return Boolean(escolha[etapa]);
}

const faz = (barbeiro, servico) => barbeiro.servicos.some(({ id }) => id === servico.id);
const fazTudo = (barbeiro, lista) => lista.every((servico) => faz(barbeiro, servico));

/** O principal primeiro, depois os adicionais. */
const servicos = () => [escolha.servico, ...(escolha.adicionais ?? [])];
const nomes = () => servicos().map(({ nome }) => nome).join(' + ');
const somar = (campo) => servicos().reduce((soma, servico) => soma + servico[campo], 0);
const total = () => `${duracao(somar('duracaoMinutos'))}, ${preco(somar('preco'))}`;
/** O horário foi escolhido quando os serviços eram outros. */
const precisaConferir = () => escolha.horario.para !== chaveDe(servicos());

const primeiraPendente = () => ETAPAS.find((etapa) => !pronta(etapa));
const podeIr = (etapa) => ETAPAS.includes(etapa) && ETAPAS.indexOf(etapa) <= ETAPAS.indexOf(primeiraPendente());

const desenhar = {
  servico: () => mostrarLista('servico', api.servicos, 'os serviços', () => listaVazia('tesoura', 'Nenhum serviço disponível no momento.', irParaCadastros()), (servico) => partesDoServico(servico)),
  adicionais: mostrarAdicionais,
  barbeiro: () => mostrarLista('barbeiro', barbeirosDosServicos, 'os barbeiros', semBarbeiros, (barbeiro) => [
    criar('b', {}, barbeiro.nome),
    criar('i', { class: 'caixinha' }),
    emTrechos(expediente(barbeiro)),
  ]),
  data: mostrarDias,
  horario: mostrarHorarios,
  contato: () => {},
  confirmacao: mostrarRevisao,
};

function irPara(etapa, historico = 'pushState') {
  const anterior = atual;
  const sentido = ETAPAS.indexOf(etapa) < ETAPAS.indexOf(anterior) ? -1 : 1;
  atual = etapa;
  if (historico) {
    history[historico]({ etapa }, '', endereco());
  }
  desenhar[etapa]();
  trocarPara(anterior, etapa, sentido);
}

function trocarPara(anterior, etapa, sentido) {
  const sai = anterior !== etapa && anterior ? painelDa(anterior) : null;
  const titulo = painelDa(etapa).querySelector('h2');
  trocarPainel(sai, painelDa(etapa), sentido, () => {
    pagina.dataset.atual = etapa;
    achar('[data-voltar]').hidden = ETAPAS.indexOf(etapa) < 1;
    mostrarProgresso();
    mostrarFicha();
    if (anterior) {
      window.scrollTo(0, 0);
      titulo.focus({ preventScroll: true });
    }
    if (comMovimento()) brilhar(titulo, { delay: 0.1, duration: etapa === 'pronto' ? 1.6 : 0.9 });
  });
}

function escolher(campo, valor) {
  const antes = escolha[campo]?.id ?? escolha[campo];
  if (campo !== 'horario' && antes !== (valor.id ?? valor)) {
    // Outro serviço, barbeiro ou dia: o horário precisa ser escolhido de novo
    escolha.horario = null;
    if (campo === 'servico') escolha.adicionais = null;
  }
  escolha[campo] = valor;
  avisoDa('horario').replaceChildren();
  conferirBarbeiro();
  irPara(primeiraPendente());
}

/** Se o barbeiro escolhido não faz todos os serviços, ele sai, e a etapa dele diz por quê. */
function conferirBarbeiro() {
  const { barbeiro } = escolha;
  const naoFaz = barbeiro ? servicos().filter((servico) => !faz(barbeiro, servico)) : [];
  avisoDa('barbeiro').replaceChildren();
  if (naoFaz.length) {
    escolha.barbeiro = null;
    escolha.horario = null;
    mostrarConteudo(avisoDa('barbeiro'), criar('p', { role: 'status' }, `${barbeiro.nome} não faz ${naoFaz.map(({ nome }) => nome).join(' nem ')}.`));
  }
}

function endereco() {
  const params = new URLSearchParams();
  if (escolha.servico) params.set('servico', escolha.servico.id);
  if (escolha.adicionais) params.set('adicionais', escolha.adicionais.map(({ id }) => id));
  if (escolha.barbeiro) params.set('barbeiro', escolha.barbeiro.id);
  if (escolha.data) params.set('data', escolha.data);
  if (escolha.horario) params.set('hora', hora(escolha.horario.inicio));
  return `${location.pathname}?${params}`.replace(/\?$/, '');
}

window.addEventListener('popstate', ({ state }) => {
  // Sem estado é só um link interno da página, como o "Ir para o conteúdo"
  if (state) {
    irPara(podeIr(state.etapa) ? state.etapa : primeiraPendente(), null);
  }
});
achar('.progresso').addEventListener('click', ({ target }) => {
  const etapa = target.closest('button')?.dataset.ir;
  if (etapa && etapa !== atual) irPara(etapa);
});
achar('[data-voltar]').addEventListener('click', () => irPara(ETAPAS[ETAPAS.indexOf(atual) - 1]));

// ---------- Progresso e resumo ----------

function mostrarProgresso() {
  const pronto = atual === 'pronto';
  achar('.progresso').querySelectorAll('button').forEach((dente) => {
    const etapa = dente.dataset.ir;
    dente.parentElement.className = [
      (pronto || pronta(etapa)) && 'feita',
      etapa === atual && 'atual',
    ].filter(Boolean).join(' ');
    dente.disabled = pronto || !podeIr(etapa);
    dente.toggleAttribute('aria-current', etapa === atual);
    if (etapa === atual) dente.setAttribute('aria-current', 'step');
  });
  achar('.progresso-texto').textContent = pronto ? '' : `Etapa ${ETAPAS.indexOf(atual) + 1} de ${ETAPAS.length}`;
}

const comPreco = (servico) => `${servico.nome}, ${preco(servico.preco)}`;
const DIA_CURTO = { weekday: 'short', day: 'numeric', month: 'short' };
const NENHUM = 'Nenhum';

function mostrarFicha() {
  const { servico, adicionais, barbeiro, data, horario } = escolha;
  const linhas = [
    ['servico', 'Serviço', servico && comPreco(servico)],
    ['adicionais', 'Adicionais', adicionais && (adicionais.length ? adicionais.map(comPreco) : NENHUM)],
    ['barbeiro', 'Barbeiro', barbeiro?.nome],
    ['data', 'Data', data && dataPorExtenso(data, DIA_CURTO)],
    ['horario', 'Horário', horario && `${hora(horario.inicio)}${precisaConferir() ? ', a conferir' : ''}`],
  ];
  const textosDa = (rotulo, valor) => criar('span', {},
    criar('span', { class: 'rotulo' }, rotulo),
    [valor || 'A escolher'].flat().map((linha) => criar('span', { class: valor ? 'valor' : 'falta' }, linha)));
  achar('[data-ficha]').replaceChildren(...linhas.map(([etapa, rotulo, valor]) => {
    const textos = textosDa(rotulo, valor);
    const desenho = etapa === 'servico' && valor && icone(servico.desenho);
    return valor
      ? criar('li', { class: valor !== NENHUM && 'cheia' }, criar('button', {
        type: 'button',
        class: desenho && 'com-icone',
        'data-mexe': Boolean(desenho),
        'aria-label': `Trocar ${rotulo.toLowerCase()}: ${juntar([valor].flat())}`,
        onclick: () => irPara(etapa),
      }, desenho, textos))
      : criar('li', {}, textos);
  }), ...(servico ? [criar('li', {}, textosDa('Total', total()))] : []));
}

// ---------- Serviço e barbeiro ----------

const irParaCadastros = () => linkDaArea('Ir para Cadastros', '/cadastros.html');

const maiorPalavra = (nome) => Math.max(...nome.split(/\s+/).map((palavra) => palavra.length));

/** A foto de um lado e os dados do outro. Num adicional, o tempo e o preço somam. */
function partesDoServico({ nome, desenho, duracaoMinutos, preco: valor }, adicional = false) {
  const mais = adicional ? '+ ' : '';
  return [
    foto(desenho, '7rem'),
    criar('b', { style: `--letras: ${maiorPalavra(nome)}` }, nome),
    criar('i', { class: 'caixinha' }),
    criar('span', { class: 'escolha-dados' },
      criar('span', {}, `${mais}${duracao(duracaoMinutos)}`), ' ',
      criar('span', { class: 'escolha-preco' }, `${mais}${preco(valor)}`)),
  ];
}

const barbeirosDosServicos = async () => (await api.barbeiros()).filter((barbeiro) => fazTudo(barbeiro, servicos()));

const outroServico = () => botao('Escolher outro serviço', () => irPara('servico'));
const outroBarbeiro = () => botao('Escolher outro barbeiro', () => irPara('barbeiro'));
const reverAdicionais = () => escolha.adicionais.length > 0 && botao('Rever adicionais', () => irPara('adicionais'));

const semBarbeiros = () => listaVazia('jaleco', `Nenhum barbeiro faz ${nomes()} no momento.`, outroServico(), reverAdicionais());

/** Serviço ou barbeiro desativado, ou que deixou de combinar, no meio do caminho: tentar de novo não resolveria. */
const refazerEscolha = ({ status }) =>
  ([404, 422].includes(status) ? [outroServico(), reverAdicionais(), outroBarbeiro()] : null);

function mostrarLista(campo, buscar, oQue, vazia, partes) {
  const alvo = conteudoDa(campo);
  carregar(alvo, {
    texto: `Carregando ${oQue}…`,
    falha: `Não deu para mostrar ${oQue}.`,
    buscar,
    mostrar(itens) {
      if (!itens.length) {
        mostrarConteudo(alvo, vazia());
        return;
      }
      mostrarConteudo(alvo, criar('ul', { class: 'escolhas uma-so' }, itens.map((item) => criar('li', {},
        criar('button', {
          type: 'button',
          class: 'escolha',
          'data-mexe': campo === 'servico',
          'aria-pressed': String(item.id === escolha[campo]?.id),
          onclick: () => escolher(campo, item),
        }, partes(item))))));
    },
  });
}

// ---------- Adicionais ----------

function mostrarAdicionais() {
  const alvo = conteudoDa('adicionais');
  // Quem marca e desmarca não perde o barbeiro nem o horário que já tinha ao chegar aqui
  const antes = { ...escolha };
  carregar(alvo, {
    texto: 'Carregando os adicionais…',
    falha: 'Não deu para mostrar os adicionais.',
    buscar: () => Promise.all([api.servicos(), api.barbeiros()]),
    mostrar([todos, barbeiros]) {
      // Se a pessoa já foi para outra etapa, a escolha dela pode ter mudado
      if (atual !== 'adicionais') return;
      const demais = todos.filter(({ id }) => id !== escolha.servico.id);
      // "Corte e barba" já traz os dois: quem não pode ir junto com o serviço nem aparece
      const outros = demais.filter((servico) => combinam(escolha.servico, servico));
      const marcado = ({ id }) => Boolean(escolha.adicionais?.some((adicional) => adicional.id === id));
      const combina = (servico) => marcado(servico) || servicos().every((escolhido) => combinam(escolhido, servico));
      const alguemFazJunto = (servico) => barbeiros.some((barbeiro) => fazTudo(barbeiro, [...servicos(), servico]));

      const soma = criar('p', { role: 'status' });
      const repetidos = criar('p', { class: 'etapa-dica' });
      const impossiveis = criar('p', { class: 'etapa-dica' }, 'Nenhum barbeiro faz os serviços apagados junto com os que você escolheu.');
      const cartoes = outros.map((servico) => criar('button', {
        type: 'button',
        class: 'escolha',
        'data-mexe': true,
        onclick: ({ currentTarget }) => {
          marcarAdicionais(outros.filter((outro) => marcado(outro) !== (outro === servico)), antes);
          atualizar();
          if (marcado(servico)) currentTarget.querySelectorAll('.icone').forEach(mexer);
        },
      }, partesDoServico(servico, true)));

      const atualizar = () => {
        outros.forEach((servico, i) => {
          cartoes[i].setAttribute('aria-pressed', String(marcado(servico)));
          cartoes[i].disabled = !marcado(servico) && !alguemFazJunto(servico);
          cartoes[i].parentElement.hidden = !combina(servico);
        });
        repetidos.textContent = porQueSairam(servicos(), demais.filter((servico) => !combina(servico)));
        repetidos.hidden = !repetidos.textContent;
        impossiveis.hidden = !cartoes.some((cartao) => cartao.disabled && !cartao.parentElement.hidden);
        soma.replaceChildren(
          criar('span', { class: 'so-leitor' }, 'Total: '),
          criar('span', {}, duracao(somar('duracaoMinutos'))), ' ',
          criar('span', {}, preco(somar('preco'))));
      };

      const lista = criar('ul', { class: 'escolhas' }, cartoes.map((cartao) => criar('li', {}, cartao)));
      // Um que já estava marcado pode ter mudado de preço ou saído do site
      if (escolha.adicionais) marcarAdicionais(outros.filter(marcado), antes);
      atualizar();
      mostrarConteudo(alvo,
        criar('p', { class: 'etapa-dica' }, outros.length
          ? 'Opcional: marque outros serviços para fazer no mesmo horário.'
          : 'Não há outros serviços para incluir.'),
        lista,
        repetidos,
        impossiveis,
        criar('div', { class: 'soma' }, soma,
          botao('Continuar', ({ target }) => ocupar(target, 'Conferindo…', continuar), 'botao botao-grande')));
    },
  });
}

/** O barbeiro e o horário de antes voltam se servirem para os adicionais marcados. */
function marcarAdicionais(adicionais, antes) {
  Object.assign(escolha, { adicionais, barbeiro: antes.barbeiro, horario: antes.horario });
  conferirBarbeiro();
  history.replaceState({ etapa: atual }, '', endereco());
  mostrarProgresso();
  mostrarFicha();
}

/** Quem já tinha um horário fica com ele, se os serviços couberem. Se não couberem, a etapa do horário explica. */
async function continuar() {
  escolha.adicionais ??= [];
  const { horario, barbeiro, data } = escolha;
  if (horario && precisaConferir()) {
    const lista = servicos();
    const pedida = hora(horario.inicio);
    // Sem resposta, o horário continua por conferir, e a etapa dele deixa tentar de novo
    const achado = await acharHorario(barbeiro, data, pedida, lista).catch(() => horario);
    // Nesse meio-tempo, a pessoa pode ter marcado outro serviço ou saído daqui
    if (atual !== 'adicionais' || escolha.horario !== horario || chaveDe(servicos()) !== chaveDe(lista)) return;
    escolha.horario = achado;
    if (!achado) avisarHorario(naoCabe(pedida));
  }
  irPara(primeiraPendente());
}

function naoCabe(pedida) {
  const { adicionais } = escolha;
  return adicionais.length
    ? `Com ${juntar(adicionais.map(({ nome }) => nome))}, o atendimento leva ${duracao(somar('duracaoMinutos'))} e não cabe às ${pedida}. Escolha outro horário.`
    : `O horário das ${pedida} não está mais livre. Escolha outro.`;
}

// ---------- Data ----------

function mostrarDias() {
  const { barbeiro } = escolha;
  const alvo = conteudoDa('data');
  const primeiro = hoje();
  const dias = Array.from({ length: DIAS_NA_TELA }, (_, i) => somarDias(primeiro, i));
  carregar(alvo, {
    texto: 'Buscando os dias com vaga…',
    falha: 'Não deu para buscar os dias com vaga.',
    buscar: () => Promise.all([
      api.diasLivres(barbeiro.id, primeiro, dias.at(-1), servicos()),
      api.diasFechados(barbeiro.id, primeiro, dias.at(-1)),
    ]),
    mostrar([livres, fechados]) {
      if (!livres.length) {
        const oQue = fechados.length === dias.length ? 'não atende' : `não tem horário livre para ${nomes()}`;
        mostrarConteudo(alvo, listaVazia('relogio', `${barbeiro.nome} ${oQue} nos próximos ${DIAS_NA_TELA} dias.`,
          outroBarbeiro(), reverAdicionais()));
        return;
      }
      const situacao = (dia) => (livres.includes(dia) ? 'livre' : fechados.includes(dia) ? 'fechado' : 'lotado');
      mostrarConteudo(alvo,
        criar('p', { class: 'etapa-dica' }, 'Em dourado, os dias com horário livre.',
          dias.some((dia) => situacao(dia) === 'lotado') && ' Os riscados não têm mais vaga.'),
        criar('ul', { class: 'dias' }, dias.map((dia) => criar('li', {}, botaoDoDia(dia, situacao(dia))))));
    },
    acoes: refazerEscolha,
  });

  const campo = outraData.elements.data;
  campo.min = primeiro;
  campo.value = escolha.data && !dias.includes(escolha.data) ? escolha.data : '';
  mostrarErros(outraData);
}

const SITUACOES = { livre: '', fechado: ', fechado', lotado: ', sem horário livre' };

function botaoDoDia(dia, situacao) {
  const ehHoje = dia === hoje();
  const livre = situacao === 'livre';
  return criar('button', {
    type: 'button',
    class: `dia dia-${situacao}`,
    disabled: !livre,
    'aria-pressed': String(livre && dia === escolha.data),
    'aria-label': `${ehHoje ? 'Hoje, ' : ''}${dataPorExtenso(dia)}${SITUACOES[situacao]}`,
    onclick: () => escolher('data', dia),
  },
  criar('span', {}, ehHoje ? 'Hoje' : semPonto(dataPorExtenso(dia, { weekday: 'short' }))),
  criar('b', {}, String(Number(dia.slice(8)))),
  criar('span', {}, situacao === 'fechado' ? 'Fechado' : semPonto(dataPorExtenso(dia, { month: 'short' }))));
}

const semPonto = (texto) => texto.replace('.', '');

outraData.addEventListener('submit', (evento) => {
  evento.preventDefault();
  const data = outraData.elements.data.value;
  const erro = data ? data < hoje() && 'Escolha hoje ou um dia depois' : 'Informe a data';
  if (mostrarErros(outraData, { data: erro || '' })) return;

  ocupar(outraData.querySelector('button'), 'Buscando…', async () => {
    const { barbeiro } = escolha;
    // Se a busca falhar, a etapa do horário explica e deixa tentar de novo
    const [livres, fechados] = await Promise.all([
      api.diasLivres(barbeiro.id, data, data, servicos()),
      api.diasFechados(barbeiro.id, data, data),
    ]).catch(() => [[data], []]);
    if (atual !== 'data') return;
    if (livres.length) escolher('data', data);
    else mostrarErros(outraData, { data: fechados.length ? 'Fechado nesse dia' : 'Sem horário livre nesse dia' });
  });
});

// ---------- Horário ----------

const PERIODOS = [['Manhã', 0, 12], ['Tarde', 12, 18], ['Noite', 18, 24]];

function mostrarHorarios() {
  const { barbeiro, data } = escolha;
  const alvo = conteudoDa('horario');
  carregar(alvo, {
    texto: 'Buscando os horários livres…',
    falha: 'Não deu para buscar os horários.',
    buscar: async () => {
      const lista = servicos();
      const livres = await api.horariosLivres(barbeiro.id, data, lista);
      const fechado = !livres.length && (await api.diasFechados(barbeiro.id, data, data)).length > 0;
      return { livres: livres.map((livre) => ({ ...livre, para: chaveDe(lista) })), fechado };
    },
    mostrar({ livres, fechado }) {
      if (livres.length) {
        mostrarConteudo(alvo, PERIODOS.map(([nome, de, ate]) => periodo(nome, livres.filter(({ inicio }) => {
          const horas = Number(inicio.slice(11, 13));
          return horas >= de && horas < ate;
        }))).filter(Boolean));
        return;
      }
      mostrarConteudo(alvo, listaVazia('relogio', [fechado
        ? `Esse dia está fechado para ${barbeiro.nome}: `
        : `${barbeiro.nome} não tem horário livre para ${nomes()} neste dia: `, emTrechos(dataPorExtenso(data)), '.'],
        botao('Escolher outro dia', () => irPara('data')), outroBarbeiro(), reverAdicionais()));
    },
    acoes: refazerEscolha,
  });
}

/** Os quartos de hora ficam sempre na mesma coluna. Onde não há horário livre, sobra um traço. */
function periodo(nome, livres) {
  if (!livres.length) return null;
  const porHora = new Map(livres.map((livre) => [hora(livre.inicio), livre]));
  const horas = livres.map(({ inicio }) => Number(inicio.slice(11, 13)));
  const casas = [];
  for (let h = horas[0]; h <= horas.at(-1); h++) {
    for (const minutos of ['00', '15', '30', '45']) {
      const horario = `${String(h).padStart(2, '0')}:${minutos}`;
      const livre = porHora.get(horario);
      casas.push(livre
        ? criar('button', {
          type: 'button',
          class: 'horario',
          'aria-pressed': String(livre.inicio === escolha.horario?.inicio),
          onclick: () => escolher('horario', livre),
        }, horario)
        : criar('span', { class: 'ocupado', 'aria-hidden': 'true' }));
    }
  }
  return criar('section', { class: 'periodo' }, criar('h3', {}, nome), criar('div', { class: 'horarios' }, casas));
}

// ---------- Contato ----------

mascararTelefone(contato.elements.telefone);

contato.addEventListener('submit', (evento) => {
  evento.preventDefault();
  const nome = contato.elements.nome.value.trim();
  const telefone = contato.elements.telefone.value.trim();
  if (!mostrarErros(contato, { nome: conferirNome(nome), telefone: conferirTelefone(telefone) })) {
    Object.assign(escolha, { nome, telefone });
    irPara('confirmacao');
  }
});

// ---------- Confirmação ----------

function mostrarRevisao() {
  const { servico, adicionais, barbeiro, horario, nome, telefone } = escolha;
  avisoDa('confirmacao').replaceChildren();
  retratar(achar('[data-retrato]'), servico.desenho);
  mostrarConteudo(conteudoDa('confirmacao'), detalhes({
    servicoNome: servico.nome,
    servicoDesenho: servico.desenho,
    servicoPreco: servico.preco,
    adicionais,
    barbeiroNome: barbeiro.nome,
    ...horario,
    preco: somar('preco'),
  }, {
    contato: [['Nome', 'contato', nome], ['Telefone', 'contato', telefone]],
    trocar: (etapa, rotulo) => criar('button', {
      type: 'button',
      class: 'botao-texto',
      'aria-label': `Trocar ${rotulo.toLowerCase()}`,
      onclick: () => irPara(etapa),
    }, 'Trocar'),
  }));
}

confirmar.addEventListener('click', () => ocupar(confirmar, 'Agendando…', agendar));

async function agendar() {
  const { barbeiro, horario, nome, telefone } = escolha;
  avisoDa('confirmacao').replaceChildren();
  let agendado;
  try {
    agendado = await api.agendar({
      cliente: { nome, telefone },
      barbeiroId: barbeiro.id,
      servicos: servicos(),
      inicio: horario.inicio,
    });
  } catch (erro) {
    explicarRecusa(erro);
    return;
  }
  mostrarPronto(agendado);
}

function explicarRecusa(erro) {
  if ([404, 409, 422].includes(erro.status)) {
    const ocupado = erro.status === 409;
    const talvezSejaSeu = semResposta && ocupado;
    semResposta = false;
    escolha.horario = null;
    irPara('horario');
    mostrarEstado(avisoDa('horario'), 'erro', talvezSejaSeu
      ? `${erro.message} Como a conexão falhou antes, pode ser o seu agendamento: confirme com a barbearia antes de escolher outro.`
      : `${erro.message}${ocupado ? ' Escolha outro horário.' : ''}`);
    return;
  }
  const { 'cliente.nome': nome, 'cliente.telefone': telefone } = erro.campos ?? {};
  if (nome || telefone) {
    irPara('contato');
    mostrarErros(contato, { nome, telefone });
    return;
  }
  semResposta = erro.status === 0;
  mostrarEstado(avisoDa('confirmacao'), 'erro', `O agendamento não foi confirmado. ${erro.message}`);
}

function mostrarPronto(agendado) {
  const { codigo } = agendado;
  mostrarConteudo(conteudoDa('pronto'),
    criar('div', { class: 'codigo' },
      criar('p', {}, 'Seu código'),
      criar('div', {},
        criar('b', {}, codigo),
        // O navegador só deixa copiar em endereços seguros
        navigator.clipboard && botao('Copiar código', () => copiar(codigo))),
      criar('p', {}, 'Guarde agora, porque ele não aparece de novo. Com o código e o seu telefone, você vê ou cancela em ',
        criar('a', { href: '/meu-horario.html', onclick: () => levarCodigo(codigo) }, 'Meu horário'), '.')),
    detalhes(agendado),
    criar('div', { class: 'pronto-acoes' },
      link('Agendar outro horário', '/agendar.html', 'botao'),
      link('Voltar ao início', '/')));

  // O agendamento terminou: voltar no navegador começa outro, sem repetir este
  const anterior = atual;
  escolha = {};
  semResposta = false;
  contato.reset();
  atual = 'pronto';
  history.replaceState({ etapa: 'servico' }, '', location.pathname);
  trocarPara(anterior, 'pronto', 1);
}

async function copiar(codigo) {
  try {
    await navigator.clipboard.writeText(codigo);
    avisar('Código copiado.');
  } catch {
    avisar('Não deu para copiar. Anote o código.', 'erro');
  }
}
