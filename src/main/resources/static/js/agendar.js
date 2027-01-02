import { api } from './api.js';
import { foto, retratar } from './desenhos.js';
import { levarCodigo, montarBilhete, totalDoBilhete } from './horario.js';
import {
  aoVoltar, avisar, botao, calar, carregar, conferirNome, conferirTelefone, criar, dataExiste, dataPorExtenso, emMinutos,
  emTrechos, hoje, hora, irParaOProximo, link, linkDaArea, listaVazia, mascararTelefone, mostrarConteudo, mostrarErros,
  mostrarEstado, ocupar, pente, preco, somarDias,
} from './interface.js';
import { brilhar, carimbar, comMovimento, mudarValor, trocarPainel } from './movimento.js';
import {
  adicionaisDe, comMaiuscula, comMinuscula, combosDe, disponivelCom, economiaDe, etapasDe, expediente, fazTudo, juntar, ofertaDe,
  oQueNaoCombina, podemIrJuntos, resumir, somar,
} from './regras.js';

const ORDEM = ['servico', 'adicionais', 'barbeiro', 'data', 'horario', 'contato', 'confirmacao'];
const DIAS_NA_TELA = 14;
const NO_COMPUTADOR = '(min-width: 60rem) and (min-height: 30rem) and (min-aspect-ratio: 1/1)'; // a mesma do agendar.css

const pagina = document.querySelector('.agendar');
const achar = (seletor) => pagina.querySelector(seletor);
// Depois de confirmado, o bilhete é o mesmo da revisão
const painelDa = (etapa) => achar(`[data-etapa="${etapa === 'pronto' ? 'confirmacao' : etapa}"]`);
const conteudoDa = (etapa) => painelDa(etapa).querySelector('[data-conteudo]');
const avisoDa = (etapa) => painelDa(etapa).querySelector('[data-aviso]');
const explicar = (etapa, ...textos) => painelDa(etapa).querySelector('[data-explica]').replaceChildren(...textos);

const contato = achar('.contato');
const outraData = achar('.outra-data');
const barra = achar('[data-barra]');
const continuar = achar('[data-continuar]');
const computador = matchMedia(NO_COMPUTADOR);

/** Os serviços ativos, com preço, e os barbeiros. Vêm uma vez só, para cada etapa aparecer na hora. */
let catalogo = { servicos: [], barbeiros: [] };

/**
 * O que já foi escolhido. Nome e telefone ficam só aqui, nunca no endereço da página.
 * O `servico` é a escolha original. Com um `combo`, valem os serviços dele, e desmarcar volta ao original.
 * Em `adicionais`, uma lista vazia é "nenhum". Sem lista, a pessoa ainda não respondeu.
 * O `horario` guarda para quem e para quais serviços foi conferido. Se isso muda, é preciso conferir de novo.
 * O `barbeiro` só sai ou muda quando a pessoa pede. Enquanto ele está aqui, as etapas só mostram o que ele faz.
 * O `peloBarbeiro` é de quem veio de "Agendar com João": a etapa do barbeiro não aparece.
 */
let escolha = {};
let atual = null;
// Quantas etapas do histórico vêm antes desta, para saber se a pessoa voltou ou avançou
let posicao = 0;
let trocouEm = 0; // o instante da última troca de etapa
// As escolhas de antes de "Mudar algo", para dar para desistir
let antesDeMudar = null;
// O que a próxima etapa precisa explicar assim que abrir
let recados = {};
// Liga quando a conexão cai no meio da confirmação e não dá para saber se o agendamento foi feito
let semResposta = false;

history.scrollRestoration = 'manual';
comecar();
// O cadastro pode ter mudado enquanto a página estava guardada. O que a pessoa já digitou fica.
aoVoltar(async () => {
  if (!atual || ['contato', 'confirmacao', 'pronto'].includes(atual)) return;
  await renovar().catch(() => {});
  irPara(podeIr(atual) ? atual : primeiraPendente(), 'replaceState');
});

/** Quem chega pelo Início já vem com o serviço ou o barbeiro no endereço. Um link também pode trazer o dia e a hora. */
function comecar() {
  const abrindo = achar('[data-abrindo]');
  const params = new URLSearchParams(location.search);
  const pedido = (campo, itens) => itens.find(({ id }) => String(id) === params.get(campo)) ?? null;

  // Sem nada escolhido, a primeira pergunta já está na tela, e só faltam os serviços
  carregar(location.search ? abrindo : conteudoDa('servico'), {
    texto: 'Abrindo o agendamento…',
    falha: 'Não deu para abrir o agendamento.',
    manter: true, // o aviso já vem escrito na página
    buscar: async () => {
      await buscarCatalogo();
      const data = dataExiste(params.get('data')) && params.get('data') >= hoje() ? params.get('data') : null;
      const dele = pedido('barbeiro', catalogo.barbeiros);
      escolha = { servico: pedido('servico', catalogo.servicos), barbeiro: dele, data };
      escolha.peloBarbeiro = Boolean(dele) && history.state?.peloBarbeiro !== false;
      if (params.get('barbeiro') && !dele) recados.geral = SAIU;
      const ids = params.get('adicionais')?.split(',') ?? [];
      manterOBarbeiro([escolha.servico, ...catalogo.servicos.filter(({ id }) => ids.includes(String(id)))].filter(Boolean));
      escolha.adicionais = lerAdicionais(params.get('adicionais'));
      const pedida = /^\d\d:\d\d$/.test(params.get('hora')) && params.get('hora');
      // Sem os adicionais no endereço, o horário vale para o serviço, e a etapa deles confere de novo se for preciso
      if (escolha.servico && barbeiro() && data && pedida) await conferirHorario(pedida);
    },
    mostrar() {
      abrindo.remove();
      painelDa('servico').hidden = true;
      delete document.documentElement.dataset.direto;
      const pedida = history.state?.etapa;
      irPara(podeIr(pedida) ? pedida : primeiraPendente(), 'replaceState');
    },
  });
}

async function buscarCatalogo() {
  const [servicos, barbeiros] = await Promise.all([api.servicos(), api.barbeiros()]);
  catalogo = { servicos, barbeiros };
}

/** Se algum não existe mais, ou se não pode ir junto, a etapa pergunta de novo. */
function lerAdicionais(texto) {
  if (!escolha.servico || texto === null) return null;
  const ids = texto.split(',').filter(Boolean);
  const achados = adicionaisDe(escolha.servico, disponivel()).filter(({ id }) => ids.includes(String(id)));
  const vaoJuntos = achados.every((um, i) => achados.slice(i + 1).every((outro) => podemIrJuntos(um, outro, disponivel())));
  return achados.length === ids.length && vaoJuntos ? achados : null;
}

// ---------- O que foi escolhido ----------

const quemFaz = (lista) => catalogo.barbeiros.filter((um) => fazTudo(um, lista));

const disponivel = () => disponivelCom(escolha.barbeiro, catalogo);

/** Com um combo, valem os serviços dele no lugar da escolha original. */
const doEscolhido = ({ servico, combo } = escolha) => (combo ? [combo.servico, ...combo.adicionais] : [servico].filter(Boolean));

/** O principal primeiro, depois os adicionais. */
const servicos = () => [...doEscolhido(), ...(escolha.adicionais ?? [])];

/** Quem a pessoa escolheu ou, se só um faz tudo, ele mesmo. */
function barbeiro() {
  if (escolha.barbeiro) return escolha.barbeiro;
  const quem = quemFaz(servicos());
  return quem.length === 1 ? quem[0] : null;
}

const economia = () => (escolha.servico ? economiaDe(servicos()[0], disponivel()) : 0);

const temOQueOferecer = (servico) =>
  combosDe(servico, disponivel()).length + adicionaisDe(servico, disponivel()).length > 0;

/** As etapas que a pessoa vai ver. Mudam com o que ela escolhe. */
function etapas(servico = escolha.servico) {
  const lista = servico === escolha.servico ? servicos() : [servico];
  return etapasDe({
    temAdicionais: Boolean(servico) && temOQueOferecer(servico),
    // Sem ninguém para atender, a etapa aparece e explica
    temBarbeiros: !escolha.peloBarbeiro && quemFaz(lista).length !== 1,
  });
}

function pronta(etapa) {
  if (etapa === 'contato') return Boolean(escolha.nome && escolha.telefone);
  if (etapa === 'horario') return Boolean(escolha.horario) && !precisaConferir();
  if (etapa === 'barbeiro') return Boolean(barbeiro());
  return Boolean(escolha[etapa]);
}

const primeiraPendente = () => etapas().find((etapa) => !pronta(etapa)) ?? 'confirmacao';

function podeIr(etapa) {
  const lista = [...etapas(), 'confirmacao'];
  return lista.includes(etapa) && lista.indexOf(etapa) <= lista.indexOf(primeiraPendente());
}

/** Para quem, em que dia e para quais serviços um horário foi conferido. */
const chaveDoHorario = () => [barbeiro()?.id, escolha.data, ...servicos().map(({ id }) => id).sort()].join();
const precisaConferir = () => escolha.horario.para !== chaveDoHorario();

/** Fica com o horário pedido se ele ainda servir. Se não servir, a etapa dele explica. */
async function conferirHorario(pedida) {
  const { horario } = escolha;
  const para = chaveDoHorario();
  const livres = await api.horariosLivres(barbeiro().id, escolha.data, servicos());
  // Nesse meio-tempo, a pessoa pode ter escolhido outra coisa
  if (para !== chaveDoHorario() || horario !== escolha.horario) return;
  const livre = livres.find(({ inicio }) => hora(inicio) === pedida);
  escolha.horario = livre ? { ...livre, para } : null;
  if (!livre) {
    recados.horario = `Às ${pedida}, ${barbeiro().nome} não tem mais vaga para ${comMinuscula(resumir(servicos()))}. Escolha outro horário.`;
  }
}

const SAIU = 'O barbeiro escolhido não está mais disponível.';

/** Se algo pedido não combina com o barbeiro escolhido, é o serviço que sai, e a próxima etapa explica. */
function manterOBarbeiro(pedidos) {
  const ajuste = oQueNaoCombina(escolha.barbeiro, escolha.servico, pedidos);
  if (!ajuste) return;
  Object.assign(escolha, { servico: ajuste.servico, combo: null, adicionais: null, horario: null });
  recados.geral = ajuste.recado;
}

/** O barbeiro só sai por aqui, porque foi a pessoa que pediu. */
function verTodosOsServicos() {
  Object.assign(escolha, { barbeiro: null, peloBarbeiro: false });
  irPara('servico', 'replaceState');
}

// ---------- Etapas ----------

const desenhar = {
  servico: mostrarServicos,
  adicionais: mostrarAdicionais,
  barbeiro: mostrarBarbeiros,
  data: mostrarDias,
  horario: mostrarHorarios,
  contato: () => {},
  confirmacao: mostrarRevisao,
};

/** As etapas do histórico que vêm antes desta, na ordem em que a pessoa passou por elas. */
const caminho = () => history.state?.antes ?? [];

/** Cada etapa entra no histórico, para o botão voltar do celular andar uma por vez. */
function irPara(etapa, historico = 'pushState') {
  const anterior = atual;
  const sentido = ORDEM.indexOf(etapa) < ORDEM.indexOf(anterior) ? -1 : 1;
  atual = etapa;
  if (etapa === 'barbeiro') escolha.peloBarbeiro = false; // quis ver os outros
  if (etapa === 'confirmacao') antesDeMudar = null;
  trocouEm = performance.now();
  const antes = historico === 'pushState' ? [...caminho(), anterior] : caminho();
  posicao = antes.length;
  history[historico]({ etapa, antes, peloBarbeiro: Boolean(escolha.peloBarbeiro) }, '', endereco());

  calar();
  desenhar[etapa]();
  mostrarRecado(etapa);
  const titulo = painelDa(etapa).querySelector('h2');
  trocarPainel(anterior !== etapa && anterior ? painelDa(anterior) : null, painelDa(etapa), sentido, () => {
    trocouEm = performance.now();
    pagina.dataset.atual = etapa;
    acompanhar();
    if (anterior) {
      window.scrollTo(0, 0);
      // O nome já recebe o foco, para poupar um toque. No Android, o teclado abre junto.
      const { nome } = contato.elements;
      (etapa === 'contato' && sentido > 0 && !nome.value ? nome : titulo).focus({ preventScroll: true });
    }
    if (comMovimento()) brilhar(titulo, { delay: 0.1, duration: 0.9 });
  });
}

function mostrarRecado(etapa) {
  const alvo = avisoDa(etapa);
  const recado = recados[etapa] ?? recados.geral;
  alvo.replaceChildren();
  if (recado) mostrarEstado(alvo, recado.tipo ?? 'aviso', recado.texto ?? recado);
  delete recados[etapa];
  delete recados.geral;
}

/** O que muda junto com cada escolha: o passo, o bilhete ao lado, a barra do celular e a foto. */
function acompanhar() {
  mostrarGuia();
  mostrarFicha();
  mostrarBarra();
  const [principal] = servicos();
  if (principal && computador.matches) retratar(achar('[data-retrato]'), principal.desenho, 'max(28vw, 80svh)');
}
computador.addEventListener('change', () => atual && acompanhar());

function escolher(campo, valor) {
  const mudou = (escolha[campo]?.id ?? escolha[campo]) !== (valor.id ?? valor);
  escolha[campo] = valor;
  if (mudou && campo === 'servico') Object.assign(escolha, { combo: null, adicionais: null });
  // Na revisão, trocar só o dia mantém a hora, se ela estiver livre. No caminho normal, a pergunta volta.
  if (mudou && campo !== 'horario' && !antesDeMudar) escolha.horario = null;
  seguir();
}

// Um toque duplo não escolhe também na etapa que acabou de entrar. Pelo teclado, `detail` é zero, e vale na hora.
pagina.addEventListener('click', (evento) => {
  if (!evento.detail || performance.now() - trocouEm > 300) return;
  evento.preventDefault();
  evento.stopPropagation();
}, true);

/** Vai para a próxima pergunta sem resposta. Quem já tinha um horário fica com ele, se os serviços couberem. */
async function seguir() {
  const daqui = atual;
  if (escolha.horario && primeiraPendente() === 'horario') {
    // Sem resposta, o horário continua por conferir, e a etapa dele deixa tentar de novo
    await conferirHorario(hora(escolha.horario.inicio)).catch(() => {});
    if (atual !== daqui) return;
  }
  const proxima = primeiraPendente();
  if (proxima === 'confirmacao' && caminho().includes('confirmacao')) voltarParaRevisao();
  else irPara(proxima);
}

/** Quem saiu da revisão para mudar algo volta à que já está no histórico, e não a uma segunda. */
const voltarParaRevisao = () => history.go(caminho().lastIndexOf('confirmacao') - caminho().length);

function endereco() {
  const params = new URLSearchParams();
  const [principal, ...adicionais] = servicos();
  if (principal) params.set('servico', principal.id);
  if (escolha.adicionais) params.set('adicionais', adicionais.map(({ id }) => id));
  // Só quem a pessoa escolheu. O único que faz tudo é achado de novo, sem prender a lista de serviços a ele.
  if (escolha.barbeiro) params.set('barbeiro', escolha.barbeiro.id);
  if (escolha.data) params.set('data', escolha.data);
  if (escolha.horario) params.set('hora', hora(escolha.horario.inicio));
  return `${location.pathname}?${params}`.replace(/\?$/, '');
}

window.addEventListener('popstate', ({ state }) => {
  // Sem estado é só um link interno da página, como o "Ir para o conteúdo"
  if (!state?.antes || !atual) return;
  // Desistiu no meio de uma mudança: a revisão mostra o que mostrava antes
  if (state.etapa === 'confirmacao' && antesDeMudar && primeiraPendente() !== 'confirmacao') escolha = antesDeMudar;
  const voltou = state.antes.length < posicao;
  posicao = state.antes.length;
  // Uma etapa que deixou de existir, ou a mesma que já está na tela, não conta como uma volta
  if (voltou && posicao && (!podeIr(state.etapa) || state.etapa === atual)) history.back();
  else irPara(podeIr(state.etapa) ? state.etapa : primeiraPendente(), 'replaceState');
});

/** O mesmo que o botão voltar do celular. Quem abriu um link no meio do caminho vai para a etapa anterior. */
achar('[data-voltar]').addEventListener('click', () => {
  const lista = [...etapas(), 'confirmacao'];
  if (antesDeMudar) {
    escolha = antesDeMudar;
    voltarParaRevisao();
  } else if (caminho().length) {
    history.back();
  } else {
    irPara(lista[lista.indexOf(atual) - 1], 'replaceState');
  }
});

const FALTA = { servico: 'um serviço', barbeiro: 'um barbeiro', data: 'um dia', horario: 'um horário' };

continuar.addEventListener('click', () => {
  if (!atual) return; // os serviços ainda não chegaram
  if (continuar.matches('.falta')) avisar(`Escolha ${FALTA[atual]} para continuar.`);
  else if (atual === 'confirmacao') ocupar(continuar, 'Agendando…', agendar);
  else if (atual === 'adicionais') ocupar(continuar, 'Conferindo…', continuarComAdicionais);
  else if (atual !== 'contato') seguir(); // o contato é um formulário e se envia sozinho
});

/** O que foi escolhido, na versão de agora do cadastro. O que não existe mais volta a ser pergunta. */
async function renovar() {
  await buscarCatalogo();
  const agora = (lista, um) => lista.find(({ id }) => id === um?.id) ?? null;
  const { servico, combo, adicionais, barbeiro: dele } = escolha;
  escolha.servico = agora(catalogo.servicos, servico);
  escolha.barbeiro = agora(catalogo.barbeiros, dele);
  if (dele && !escolha.barbeiro) {
    escolha.peloBarbeiro = false;
    recados.geral = SAIU;
  }
  escolha.combo = (combo && escolha.servico && combosDe(escolha.servico, disponivel()).find(({ nome }) => nome === combo.nome)) || null;
  escolha.adicionais = adicionais?.map((um) => agora(catalogo.servicos, um)) ?? null;
  const mudou = !escolha.servico || Boolean(combo) !== Boolean(escolha.combo) || escolha.adicionais?.includes(null);
  if (mudou) Object.assign(escolha, { combo: null, adicionais: null });
  manterOBarbeiro(servicos());
}

// ---------- Passo, bilhete e barra ----------

function mostrarGuia() {
  const comeco = atual === 'servico' && !antesDeMudar;
  const voltar = achar('[data-voltar]');
  achar('[data-ao-inicio]').hidden = !comeco;
  voltar.hidden = comeco || atual === 'pronto';
  voltar.textContent = antesDeMudar ? 'Voltar sem mudar' : 'Voltar';
  achar('[data-passo]').textContent = passo();
}

function passo() {
  if (atual === 'pronto') return 'Agendado';
  if (atual === 'confirmacao') return 'Último passo';
  const numero = etapas().indexOf(atual) + 1;
  const total = quantasEtapas();
  return `Passo ${numero}${total ? ` de ${total}` : ''}`;
}

/** Antes de escolher o serviço, o total só aparece se for o mesmo para qualquer um deles. */
function quantasEtapas() {
  if (escolha.servico) return etapas().length;
  const totais = new Set(disponivel().servicos.map((servico) => etapas(servico).length));
  return totais.size === 1 && [...totais][0];
}

const semPonto = (texto) => texto.replaceAll('.', '');
const diaCurto = (data) => comMaiuscula(semPonto(dataPorExtenso(data, { weekday: 'short', day: 'numeric', month: 'short' })));

function mostrarFicha() {
  const lista = servicos();
  const { data, horario } = escolha;
  const proxima = etapas()[etapas().indexOf(atual) + 1];
  const falta = (etapa) => (etapa === proxima ? 'Próximo passo' : 'A escolher');
  const trocar = (etapa, oQue, valor) => criar('button',
    { type: 'button', 'aria-label': `Trocar ${oQue}: ${valor}`, onclick: () => irPara(etapa) }, valor);

  const quem = barbeiro()?.nome;
  const linhas = [
    ['Serviço', lista.length ? trocar('servico', 'serviço', resumir(lista)) : falta('servico')],
    ['Barbeiro', quem && lista.length && temOutroBarbeiro() ? trocar('barbeiro', 'barbeiro', quem) : quem ? criar('b', {}, quem) : falta('barbeiro')],
    ['Quando', data
      ? [trocar('data', 'dia', diaCurto(data)), horario && [', ', trocar('horario', 'horário', `às ${hora(horario.inicio)}`)]]
      : falta('data')],
  ];
  achar('[data-ficha]').replaceChildren(...linhas.map(([rotulo, valor]) =>
    criar('div', {}, criar('dt', {}, rotulo), criar('dd', {}, [valor].flat(2)))));

  mudarValor(achar('[data-total]'), preco(somar(lista)));
  const selo = achar('[data-economia]');
  selo.hidden = !economia();
  selo.textContent = economia() ? `Economia\u00a0de ${preco(economia())}` : '';
}

const temOutroBarbeiro = () => quemFaz(servicos()).length > 1;

/** No celular, a barra traz o resumo, o total e o botão, em todas as etapas. No computador, só o botão, quando há o que continuar. */
function mostrarBarra() {
  const lista = servicos();
  barra.hidden = atual === 'pronto';
  achar('[data-resumo]').textContent = lista.length ? resumir(lista) : 'Total';
  mudarValor(achar('[data-soma]'), preco(somar(lista)));

  continuar.classList.toggle('falta', !['adicionais', 'contato', 'confirmacao'].includes(atual) && !pronta(atual));
  continuar.type = atual === 'contato' ? 'submit' : 'button';
  const [texto, detalhe] = textoDoBotao();
  continuar.replaceChildren(texto, criar('span', { class: 'so-computador' }, detalhe));
}

const ARTIGOS = { CORTE: 'o ', BARBA: 'a ', SOBRANCELHA: 'a ', NEVOU: 'o ', LUZES: 'as ' };

/** A segunda parte não cabe na barra do celular. */
function textoDoBotao() {
  if (atual === 'contato') return ['Revisar', ' agendamento'];
  if (atual === 'confirmacao') return ['Confirmar', ' agendamento'];
  if (atual !== 'adicionais') return ['Continuar', ''];
  const lista = servicos();
  if (escolha.combo && lista.length === 1 + escolha.combo.adicionais.length) return ['Continuar', ' com o combo'];
  if (lista.length > 2) return ['Continuar', ` com os ${lista.length} serviços`];
  const nomes = comMinuscula(resumir(lista));
  return ['Continuar', lista.length > 1 ? ` com ${nomes}` : ` só com ${ARTIGOS[lista[0].desenho] ?? ''}${nomes}`];
}

// ---------- Serviço ----------

/**
 * O cartão grande: a foto em cima e, numa tira escura, o nome e o preço. O completo tem duas fotos.
 * A letra diminui só o necessário para o nome caber numa linha.
 */
function cartao({ fotos, nome, valor, riscado, largura }, aoClicar) {
  return criar('button', { type: 'button', class: 'cartao', onclick: aoClicar },
    criar('span', { class: 'cartao-fotos' }, fotos.map((desenho) => foto(desenho, largura))),
    criar('span', { class: 'cartao-texto noite' },
      criar('b', { style: `--letras: ${nome.length}` }, nome),
      criar('span', { class: 'cartao-preco' }, criar('span', {}, valor),
        riscado && [criar('span', { class: 'so-leitor' }, ' em vez de '), criar('s', {}, riscado)])),
    criar('span', { class: 'selo' }));
}

const mostrarSelo = (elemento, texto) => {
  const selo = elemento.querySelector('.selo');
  selo.textContent = texto || '';
  selo.hidden = !texto;
};

const irParaCadastros = () => linkDaArea('Ir para Cadastros', '/cadastros.html');

function mostrarServicos() {
  const alvo = conteudoDa('servico');
  const lista = disponivel().servicos;
  const nome = escolha.barbeiro?.nome;
  const verTodos = (classe) => botao('Ver todos os serviços', verTodosOsServicos, classe);
  if (!catalogo.servicos.length) {
    mostrarConteudo(alvo, listaVazia('tesoura', 'Nenhum serviço disponível no momento.', irParaCadastros()));
    return;
  }
  // Quem faz tudo já mostra a lista inteira, e o link não teria o que acrescentar
  const temMais = lista.length > 0 && lista.length < catalogo.servicos.length;
  explicar('servico', nome
    ? criar('span', { class: 'com-quem' }, criar('b', {}, `Com ${nome}`), temMais && [' ', verTodos('voltar')])
    : 'Escolha o serviço para começar.');
  if (!lista.length) {
    mostrarConteudo(alvo, listaVazia('jaleco', `${nome} não tem serviço disponível no momento.`, verTodos()));
    return;
  }
  mostrarConteudo(alvo, criar('ul', { class: 'cartoes em-pares' }, lista.map((servico) => {
    const escolhido = servico.id === escolha.servico?.id;
    const oferta = ofertaDe(servico, disponivel());
    const elemento = cartao({
      fotos: [servico.desenho],
      nome: servico.nome,
      valor: preco(servico.preco),
      riscado: oferta && preco(oferta.separado),
      largura: `${NO_COMPUTADOR} 21vw, 40vw`,
    }, () => escolher('servico', servico));
    elemento.setAttribute('aria-pressed', String(escolhido));
    mostrarSelo(elemento, escolhido ? 'Escolhido' : oferta && `Economize ${preco(oferta.economia)}`);
    return criar('li', {}, elemento);
  })));
}

// ---------- Combos e adicionais ----------

const PERGUNTAS = {
  CORTE: 'Aproveita e corta o cabelo?',
  BARBA: 'Aproveita e faz a barba?',
  SOBRANCELHA: 'Aproveita e faz a sobrancelha?',
};

/** A pergunta oferece o que falta para o combo. Sem combo, oferece o adicional, se só houver um. */
function perguntar(combos, adicionais) {
  if (combos.length) {
    return { CORTE: PERGUNTAS.BARBA, BARBA: PERGUNTAS.CORTE }[escolha.servico.desenho] ?? 'Aproveita e faz o completo?';
  }
  return (adicionais.length === 1 && PERGUNTAS[adicionais[0].desenho]) || 'Algo mais?';
}

/** A linha de um adicional que fica embaixo dos combos diz o que ele deixa de fora. */
const DETALHES = {
  CORTE: { SOBRANCELHA: 'Sem barba, só um detalhe' },
  BARBA: { SOBRANCELHA: 'Sem corte, só um detalhe' },
  SOBRANCELHA: { CORTE: 'Sem barba, só o cabelo', BARBA: 'Sem corte, só a barba' },
};

function mostrarAdicionais() {
  const { servico } = escolha;
  const combos = combosDe(servico, disponivel());
  const avulsos = adicionaisDe(servico, disponivel());
  // Com o combo, a sobrancelha do cartão completo não aparece de novo embaixo
  const noCompleto = combos.flatMap(({ adicionais }) => adicionais);
  const comO = (combo) => adicionaisDe(combo.servico, disponivel()).filter((outro) => !noCompleto.includes(outro));
  const oferecidos = () => (escolha.combo ? comO(escolha.combo) : avulsos);

  const titulo = painelDa('adicionais').querySelector('h2');
  titulo.replaceChildren(perguntar(combos, avulsos));
  explicar('adicionais',
    criar('span', { class: 'so-computador' }, `Você escolheu ${servico.nome}, ${preco(servico.preco)}. `),
    combos.length ? 'No combo sai mais barato.' : 'Marque o que quiser fazer junto.');

  const doCombo = combos.map((combo) => cartao({
    fotos: ['CORTE_E_BARBA', ...combo.adicionais.map(({ desenho }) => desenho)],
    nome: combo.nome,
    valor: preco(combo.preco),
    riscado: preco(combo.separado),
    largura: combo.adicionais.length ? `${NO_COMPUTADOR} 17vw, 46vw` : `${NO_COMPUTADOR} 32vw, 92vw`,
  }, () => {
    escolha.combo = escolha.combo?.nome === combo.nome ? null : combo;
    // O que o combo não leva junto sai. Os serviços de outros tipos ficam.
    escolha.adicionais = (escolha.adicionais ?? []).filter((outro) => oferecidos().includes(outro));
    aoMudar();
  }));

  const outros = catalogo.servicos.filter((um) => avulsos.includes(um) || combos.some((combo) => comO(combo).includes(um)));
  const doAdicional = outros.map((outro) => {
    const aoClicar = () => {
      escolha.adicionais = alternar(outro);
      aoMudar();
    };
    return combos.length
      ? linha(outro, DETALHES[servico.desenho]?.[outro.desenho], aoClicar)
      : cartao({
        fotos: [outro.desenho],
        nome: outro.nome,
        valor: `+ ${preco(outro.preco)}`,
        largura: `${NO_COMPUTADOR} ${outros.length > 1 ? 32 : 65}vw, ${outros.length > 3 ? 46 : 92}vw`,
      }, aoClicar);
  });

  const pintar = () => {
    combos.forEach((combo, i) => {
      const escolhido = combo.nome === escolha.combo?.nome;
      const economize = `conomize ${preco(combo.economia)}`;
      doCombo[i].setAttribute('aria-pressed', String(escolhido));
      mostrarSelo(doCombo[i], escolhido ? 'Escolhido' : combo.adicionais.length ? `Completo: e${economize}` : `E${economize}`);
    });
    outros.forEach((outro, i) => {
      const marcado = Boolean(escolha.adicionais?.includes(outro));
      const elemento = doAdicional[i];
      elemento.setAttribute('aria-pressed', String(marcado));
      elemento.parentElement.hidden = !oferecidos().includes(outro);
      // Só dá para marcar o que algum barbeiro faz junto com o resto
      elemento.disabled = !marcado && !disponivel().barbeiros.some((um) => fazTudo(um, [...doEscolhido(), ...alternar(outro)]));
      mostrarSelo(elemento, elemento.disabled ? 'Nenhum barbeiro faz junto' : !combos.length && marcado && 'Escolhido');
    });
  };
  const aoMudar = () => {
    pintar();
    history.replaceState(history.state, '', endereco());
    acompanhar();
  };

  const lista = (classe, elementos) => elementos.length > 0
    && criar('ul', { class: classe }, elementos.map((elemento) => criar('li', {}, elemento)));
  const grade = `cartoes${outros.length > 3 ? ' em-pares' : ''}`;
  mostrarConteudo(conteudoDa('adicionais'),
    combos.length ? [lista('cartoes', doCombo), lista('linhas', doAdicional)].filter(Boolean) : lista(grade, doAdicional));
  pintar();
}

/** Os adicionais depois de marcar ou desmarcar este. Quando dois não vão juntos, como Corte e Barba, marcar um tira o outro. */
function alternar(servico) {
  const marcados = escolha.adicionais ?? [];
  if (marcados.includes(servico)) return marcados.filter((outro) => outro !== servico);
  const ficam = marcados.filter((outro) => podemIrJuntos(outro, servico, disponivel()));
  return catalogo.servicos.filter((um) => um === servico || ficam.includes(um));
}

function linha(servico, detalhe, aoClicar) {
  const nome = comMinuscula(servico.nome);
  return criar('button', { type: 'button', class: 'linha', onclick: aoClicar },
    foto(servico.desenho, '6rem'),
    criar('span', { class: 'linha-texto' },
      criar('small', { class: 'so-computador' }, detalhe ?? 'No mesmo horário'),
      criar('b', { class: 'so-computador' }, `Adicionar ${nome}`),
      criar('b', { class: 'so-celular' }, detalhe ? `Só ${nome}` : servico.nome),
      criar('span', { class: 'selo' })),
    criar('span', { class: 'linha-preco' }, `+ ${preco(servico.preco)}`),
    criar('i', { class: 'caixinha' }));
}

async function continuarComAdicionais() {
  escolha.adicionais ??= [];
  await seguir();
}

// ---------- Barbeiro ----------

const nomes = () => juntar(servicos().map(({ nome }) => nome));

/** Serviço ou barbeiro que mudou no meio do caminho: antes de escolher de novo, busca o cadastro de agora. */
const reabrir = (texto, etapa) => botao(texto, ({ target }) => ocupar(target, 'Abrindo…', async () => {
  await renovar().catch(() => {});
  if (etapa === 'barbeiro') escolha.peloBarbeiro = false;
  irPara(etapas().includes(etapa) ? etapa : primeiraPendente());
}));
const outroServico = () => reabrir('Escolher outro serviço', 'servico');
const outroBarbeiro = () => temOutroBarbeiro() && reabrir('Escolher outro barbeiro', 'barbeiro');
const reverAdicionais = () => servicos().length > 1 && reabrir('Rever adicionais', 'adicionais');

/** Tentar de novo não resolveria. */
const refazerEscolha = ({ status }) =>
  ([404, 422].includes(status) ? [outroServico(), reverAdicionais(), outroBarbeiro()].filter(Boolean) : null);

/** Todos os pentes vão da mesma hora à mesma hora, para dar para comparar. */
function mostrarBarbeiros() {
  const alvo = conteudoDa('barbeiro');
  const quem = quemFaz(servicos());
  if (!quem.length) {
    mostrarConteudo(alvo, listaVazia('jaleco', `Nenhum barbeiro faz ${nomes()} no momento.`, outroServico(), reverAdicionais()));
    return;
  }
  const inicio = Math.min(...quem.map((um) => emMinutos(um.inicioExpediente)));
  const fim = Math.max(...quem.map((um) => emMinutos(um.fimExpediente)));
  mostrarConteudo(alvo, criar('ul', { class: 'barbeiros' }, quem.map((um) => criar('li', {},
    criar('button', {
      type: 'button',
      class: 'barbeiro',
      'aria-pressed': String(um.id === escolha.barbeiro?.id),
      onclick: () => escolher('barbeiro', um),
    },
    criar('span', { class: 'barbeiro-texto' }, criar('b', {}, um.nome), emTrechos(expediente(um))),
    criar('span', { class: 'barbeiro-pente', 'aria-hidden': 'true' }, pente({
      inicio,
      fim,
      ativo: (minuto) => minuto >= emMinutos(um.inicioExpediente) && minuto <= emMinutos(um.fimExpediente),
      descricao: '',
    })))))));
}

// ---------- Data ----------

function mostrarDias() {
  const { id, nome } = barbeiro();
  const alvo = conteudoDa('data');
  const primeiro = hoje();
  const dias = Array.from({ length: DIAS_NA_TELA }, (_, i) => somarDias(primeiro, i));
  explicar('data', `Com ${nome}, nos próximos ${DIAS_NA_TELA} dias.`);
  outraData.classList.remove('aberta');
  carregar(alvo, {
    texto: 'Buscando os dias com vaga…',
    falha: 'Não deu para buscar os dias com vaga.',
    buscar: () => Promise.all([
      api.diasLivres(id, primeiro, dias.at(-1), servicos()),
      api.diasFechados(id, primeiro, dias.at(-1)),
    ]),
    mostrar([livres, fechados]) {
      if (!livres.length) {
        const oQue = fechados.length === dias.length ? 'não atende' : `não tem horário livre para ${nomes()}`;
        mostrarConteudo(alvo, listaVazia('relogio', `${nome} ${oQue} nos próximos ${DIAS_NA_TELA} dias.`,
          outroBarbeiro(), reverAdicionais()));
        outraData.classList.add('aberta');
        return;
      }
      const situacao = (dia) => (livres.includes(dia) ? 'livre' : fechados.includes(dia) ? 'fechado' : 'lotado');
      if (dias.some((dia) => situacao(dia) === 'lotado')) {
        explicar('data', `Com ${nome}, nos próximos ${DIAS_NA_TELA} dias. Os riscados não têm mais vaga.`);
      }
      mostrarConteudo(alvo, criar('ul', { class: 'dias' },
        dias.map((dia) => criar('li', {}, botaoDoDia(dia, situacao(dia)))),
        // No celular, o campo de data só ocupa lugar para quem precisa dele
        criar('li', { class: 'mais-datas' }, botao('Outra data', abrirOutraData, 'dia'))));
      outraData.classList.toggle('aberta', Boolean(outraData.elements.data.value));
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
  criar('span', {}, ehHoje ? 'Hoje' : comMaiuscula(semPonto(dataPorExtenso(dia, { weekday: 'short' })))),
  criar('b', {}, String(Number(dia.slice(8)))),
  criar('span', {}, situacao === 'fechado' ? 'Fechado' : semPonto(dataPorExtenso(dia, { month: 'short' }))));
}

function abrirOutraData() {
  const campo = outraData.elements.data;
  outraData.classList.add('aberta');
  campo.focus();
  // Já abre o calendário do aparelho. Onde não dá, a pessoa toca no campo.
  try { campo.showPicker(); } catch { /* segue com o campo em foco */ }
}

outraData.addEventListener('submit', (evento) => {
  evento.preventDefault();
  const data = outraData.elements.data.value;
  const erro = data ? data < hoje() && 'Escolha hoje ou um dia depois' : 'Informe a data';
  if (mostrarErros(outraData, { data: erro || '' })) return;

  ocupar(outraData.querySelector('button'), 'Buscando…', async () => {
    const { id } = barbeiro();
    // Se a busca falhar, a etapa do horário explica e deixa tentar de novo
    const [livres, fechados] = await Promise.all([
      api.diasLivres(id, data, data, servicos()),
      api.diasFechados(id, data, data),
    ]).catch(() => [[data], []]);
    if (atual !== 'data') return;
    if (livres.length) escolher('data', data);
    else mostrarErros(outraData, { data: fechados.length ? 'Fechado nesse dia' : 'Sem horário livre nesse dia' });
  });
});

// ---------- Horário ----------

const PERIODOS = [['Manhã', 0, 12], ['Tarde', 12, 18], ['Noite', 18, 24]];

function mostrarHorarios() {
  const { id, nome } = barbeiro();
  const { data } = escolha;
  const alvo = conteudoDa('horario');
  explicar('horario', emTrechos(`${comMaiuscula(dataPorExtenso(data))}, com ${nome}.`));
  carregar(alvo, {
    texto: 'Buscando os horários livres…',
    falha: 'Não deu para buscar os horários.',
    buscar: async () => {
      const para = chaveDoHorario();
      const livres = await api.horariosLivres(id, data, servicos());
      const fechado = !livres.length && (await api.diasFechados(id, data, data)).length > 0;
      return { livres: livres.map((livre) => ({ ...livre, para })), fechado };
    },
    mostrar({ livres, fechado }) {
      if (livres.length) {
        mostrarConteudo(alvo, PERIODOS.map(([periodo, de, ate]) => pentear(periodo, livres.filter(({ inicio }) => {
          const horas = Number(inicio.slice(11, 13));
          return horas >= de && horas < ate;
        }))).filter(Boolean));
        return;
      }
      mostrarConteudo(alvo, listaVazia('relogio', [fechado
        ? `Esse dia está fechado para ${nome}: `
        : `${nome} não tem horário livre para ${nomes()} neste dia: `, emTrechos(dataPorExtenso(data)), '.'],
      botao('Escolher outro dia', () => irPara('data')), outroBarbeiro(), reverAdicionais()));
    },
    acoes: refazerEscolha,
  });
}

/** Cada horário livre é um dente do pente: o da hora cheia é mais comprido. Onde não há vaga, sobra só a raiz. */
function pentear(periodo, livres) {
  if (!livres.length) return null;
  const porHora = new Map(livres.map((livre) => [hora(livre.inicio), livre]));
  const horas = livres.map(({ inicio }) => Number(inicio.slice(11, 13)));
  const dentes = [];
  for (let h = horas[0]; h <= horas.at(-1); h++) {
    for (const minutos of ['00', '30']) {
      const horario = `${String(h).padStart(2, '0')}:${minutos}`;
      const livre = porHora.get(horario);
      dentes.push(livre
        ? criar('button', {
          type: 'button',
          class: `horario${minutos === '00' ? ' cheia' : ''}`,
          'aria-pressed': String(livre.inicio === escolha.horario?.inicio),
          onclick: () => escolher('horario', livre),
        }, criar('span', {}, horario))
        : criar('span', { class: 'ocupado', 'aria-hidden': 'true' }));
    }
  }
  return criar('section', { class: 'periodo' }, criar('h3', {}, periodo), criar('div', { class: 'horarios' }, dentes));
}

// ---------- Contato ----------

mascararTelefone(contato.elements.telefone);

/** Com o teclado aberto, o nome do campo, o que foi digitado e o erro ficam à vista, acima da barra. */
function mostrarCampo() {
  const campo = pagina.contains(document.activeElement) && document.activeElement.closest('.campo');
  if (!campo) return;
  const { offsetTop: alto, height: altura } = window.visualViewport;
  const { top, bottom } = campo.getBoundingClientRect();
  const fim = Math.min(alto + altura, barra.getBoundingClientRect().top) - 12;
  const comeco = top - alto - 12;
  if (bottom > fim || comeco < 0) window.scrollBy(0, Math.min(comeco, bottom - fim));
}
window.visualViewport?.addEventListener('resize', mostrarCampo);
contato.addEventListener('focusin', () => requestAnimationFrame(mostrarCampo));
irParaOProximo(contato.elements.nome, contato.elements.telefone);

contato.addEventListener('submit', (evento) => {
  evento.preventDefault();
  const nome = contato.elements.nome.value.trim();
  const telefone = contato.elements.telefone.value.trim();
  if (mostrarErros(contato, { nome: conferirNome(nome), telefone: conferirTelefone(telefone) })) {
    mostrarCampo();
    return;
  }
  Object.assign(escolha, { nome, telefone });
  seguir();
});

// ---------- Revisão ----------

const tituloDoBilhete = (texto, classe) => criar('h2', { id: 'etapa-confirmacao', class: classe, tabindex: '-1' }, texto);
const rotuloDoTotal = () => (economia() ? 'Total do combo' : 'Total');

function mostrarRevisao() {
  const { horario, nome, telefone } = escolha;
  const [principal, ...adicionais] = servicos();
  const bilhete = conteudoDa('confirmacao');
  const trocar = (etapa, texto) => criar('button', {
    type: 'button',
    class: 'voltar',
    onclick: () => {
      antesDeMudar = { ...escolha };
      escolha.barbeiro = barbeiro(); // o do bilhete continua, mesmo se a pessoa não precisou escolher
      irPara(etapa);
    },
  }, texto);

  const mudarAlgo = criar('button', {
    type: 'button',
    class: 'voltar',
    'aria-expanded': 'false',
    onclick: () => {
      const mudando = bilhete.classList.toggle('mudando');
      mudarAlgo.setAttribute('aria-expanded', String(mudando));
      mudarAlgo.textContent = mudando ? 'Deixar como está' : 'Mudar algo';
    },
  }, 'Mudar algo');

  bilhete.classList.remove('mudando');
  mostrarConteudo(bilhete, montarBilhete({
    agendado: { servicoNome: principal.nome, servicoDesenho: principal.desenho, adicionais, barbeiroNome: barbeiro().nome, ...horario },
    titulo: tituloDoBilhete('Tudo certo?', 'titulo'),
    trocas: {
      servico: criar('span', { class: 'trocas' }, trocar('servico', 'Trocar serviço')),
      quando: [trocar('data', 'Trocar dia'), trocar('horario', 'Trocar horário')],
      barbeiro: temOutroBarbeiro() && trocar('barbeiro', 'Trocar barbeiro'),
      adicionais: etapas().includes('adicionais') && trocar('adicionais', adicionais.length ? 'Trocar adicional' : 'Escolher adicional'),
    },
    contato: [
      ['Cliente', nome, trocar('contato', 'Trocar nome')],
      ['Telefone', emTrechos(telefone), trocar('contato', 'Trocar telefone')],
    ],
    pe: criar('div', { class: 'bilhete-fim' },
      criar('div', { 'data-aviso': '' }),
      criar('div', { class: 'bilhete-pe' },
        totalDoBilhete(rotuloDoTotal(), somar(servicos())),
        criar('div', { class: 'bilhete-acoes' },
          mudarAlgo,
          botao('Confirmar agendamento', ({ target }) => ocupar(target, 'Agendando…', agendar), 'botao botao-grande')))),
  }));
}

// ---------- Confirmação ----------

async function agendar() {
  const { horario, nome, telefone } = escolha;
  avisoDa('confirmacao').replaceChildren();
  let agendado;
  try {
    agendado = await api.agendar({
      cliente: { nome, telefone },
      barbeiroId: barbeiro().id,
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
    recados.horario = {
      tipo: 'erro',
      texto: talvezSejaSeu
        ? `${erro.message} Como a conexão falhou antes, pode ser o seu agendamento: confirme com a barbearia antes de escolher outro.`
        : `${erro.message}${ocupado ? ' Escolha outro horário.' : ''}`,
    };
    irPara('horario');
    return;
  }
  const { 'cliente.nome': nome, 'cliente.telefone': telefone } = erro.campos ?? {};
  if (nome || telefone) {
    irPara('contato');
    mostrarErros(contato, { nome, telefone });
    mostrarCampo();
    return;
  }
  semResposta = erro.status === 0;
  mostrarEstado(avisoDa('confirmacao'), 'erro', `O agendamento não foi confirmado. ${erro.message}`);
}

/** O mesmo bilhete da revisão, agora com o carimbo e o código. */
function mostrarPronto(agendado) {
  const { codigo } = agendado;
  const bilhete = conteudoDa('confirmacao');
  const titulo = tituloDoBilhete('Horário marcado', 'carimbo');
  const liberado = criar('div', { class: 'codigo' },
    criar('div', { class: 'codigo-tira noite' },
      criar('p', {}, 'Seu código para ver ou cancelar ', criar('b', {}, codigo)),
      // O navegador só deixa copiar em endereços seguros
      navigator.clipboard && botao('Copiar código', () => copiar(codigo))),
    criar('p', {}, 'Guarde agora, porque ele não aparece de novo. Com o código e o seu telefone, você vê ou cancela em ',
      criar('a', { href: '/meu-horario.html', onclick: () => levarCodigo(codigo) }, 'Meu horário'), '.'));
  const [, corpo] = montarBilhete({
    agendado,
    titulo,
    codigo: liberado,
    contato: [['Cliente', escolha.nome], ['Telefone', emTrechos(escolha.telefone)]],
    pe: criar('div', { class: 'bilhete-pe' },
      totalDoBilhete(rotuloDoTotal(), agendado.preco),
      criar('div', { class: 'bilhete-acoes' },
        link('Voltar ao início', '/', 'voltar'),
        link('Agendar outro horário', '/agendar.html'))),
  });
  bilhete.classList.remove('mudando');
  bilhete.querySelector('.bilhete-corpo').replaceWith(corpo);

  // O agendamento terminou: voltar no navegador começa outro, sem repetir este
  escolha = {};
  semResposta = false;
  contato.reset();
  atual = 'pronto';
  pagina.dataset.atual = atual;
  history.replaceState({ etapa: 'servico', antes: caminho() }, '', location.pathname);
  mostrarGuia();
  mostrarBarra();
  window.scrollTo(0, 0);
  titulo.focus({ preventScroll: true });
  carimbar(titulo, bilhete, liberado);
}

async function copiar(codigo) {
  try {
    await navigator.clipboard.writeText(codigo);
    avisar('Código copiado.');
  } catch {
    avisar('Não deu para copiar. Anote o código.', 'erro');
  }
}
