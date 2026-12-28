import { api } from './api.js';
import { icone } from './desenhos.js';
import { nomesDosServicos } from './horario.js';
import {
  aoVoltar, atualizarPente, avisar, botao, carregar, confirmar, criar, dataExiste, dataPorExtenso, emMinutos, emTrechos, hoje, hora,
  link, listaVazia, mostrarConteudo, pente, preco, retirar, somarDias, telefone,
} from './interface.js';
import { atualizarLinhas, comMovimento, fechar, substituir } from './movimento.js';
import { usaODente } from './regras.js';
import { aoMudarSom, somBloqueado, somLigado, tocar, trocarSom } from './som.js';

const INTERVALO = 10000;
const PERIODOS = [['hoje', 'Hoje'], ['amanha', 'Amanhã'], ['semana', 'Próximos 7 dias']];

const achar = (seletor) => document.querySelector(seletor);
const lista = achar('[data-agenda]');
const titulo = achar('h1');
const campoData = achar('#data');

let barbeiros = [];
let desativados = [];
let desativadosComHorario = [];
// null mostra todos
let barbeiroId = null;
// Sem período, vale a data escolhida
let periodo = 'semana';
let data = null;
// O que foi pedido por último e o que a lista já mostra, para saber se é a mesma vista sendo atualizada
let pedida = '';
let naTela = '';
// Muda a cada pedido de quem usa, para uma busca automática que começou antes não passar por cima
let vez = 0;
let cancelando = false;

lerEndereco();
comecar();
aoVoltar(comecar);

function lerEndereco() {
  const params = new URLSearchParams(location.search);
  if (dataExiste(params.get('data'))) {
    escolherDia(params.get('data'));
  } else if (PERIODOS.some(([nome]) => nome === params.get('periodo'))) {
    periodo = params.get('periodo');
  }
  barbeiroId = Number(params.get('barbeiro')) || null;
}

function comecar() {
  carregar(lista, {
    texto: 'Carregando a agenda…',
    falha: 'Não deu para abrir a agenda.',
    manter: Boolean(naTela),
    buscar: buscarBarbeiros,
    mostrar() {
      achar('.filtros').hidden = !todos().length;
      if (!todos().length) {
        mostrarConteudo(lista, listaVazia('jaleco', 'Nenhum barbeiro cadastrado ainda.', link('Cadastrar barbeiro', '/cadastros.html')));
        return;
      }
      if (!acharBarbeiro(barbeiroId)) barbeiroId = null;
      abrir().then(buscarNovidades);
    },
  });
}

async function buscarBarbeiros() {
  [barbeiros, desativados] = await Promise.all([api.barbeiros(), api.barbeirosDesativados()]);
}

const todos = () => [...barbeiros, ...desativados];
const acharBarbeiro = (procurado) => todos().find(({ id }) => id === procurado);

// ---------- Período e barbeiro ----------

/** O primeiro e o último dia. Calculado na hora, para "Hoje" continuar certo depois da meia-noite. */
function dias() {
  const agora = hoje();
  if (periodo === 'semana') return [agora, somarDias(agora, 6)];
  const dia = periodo === 'hoje' ? agora : periodo === 'amanha' ? somarDias(agora, 1) : data;
  return [dia, dia];
}

function escolherDia(dia) {
  data = dia;
  periodo = dia === hoje() ? 'hoje' : dia === somarDias(hoje(), 1) ? 'amanha' : null;
}

function escolhas(alvo, nome, opcoes, escolhida, aoEscolher) {
  const chave = JSON.stringify(opcoes);
  // Só refaz os botões quando eles mudam, para não tirar o foco
  if (alvo.dataset.chave !== chave) {
    alvo.dataset.chave = chave;
    alvo.replaceChildren(...opcoes.map(([valor, texto]) => criar('label', {},
      criar('input', {
        type: 'radio',
        name: nome,
        value: valor ?? '',
        onchange: () => {
          aoEscolher(valor);
          abrir();
        },
      }),
      criar('span', {}, texto))));
  }
  alvo.querySelectorAll('input').forEach((entrada, i) => {
    entrada.checked = opcoes[i][0] === escolhida;
  });
}

function mostrarFiltros() {
  escolhas(achar('[data-periodos]'), 'periodo', PERIODOS, periodo, (escolhido) => {
    periodo = escolhido;
  });
  // Quem foi desativado só aparece enquanto tiver agendamento nos dias mostrados
  const comHorario = desativados.filter(({ id }) => id === barbeiroId || desativadosComHorario.includes(id));
  escolhas(achar('[data-barbeiros]'), 'barbeiro',
    [[null, 'Todos'], ...[...barbeiros, ...comHorario].map(({ id, nome }) => [id, nome])], barbeiroId, (escolhido) => {
      barbeiroId = escolhido;
    });
  const [primeiro, ultimo] = dias();
  // Não mexe no campo enquanto a pessoa digita a data nele
  if (document.activeElement !== campoData) campoData.value = primeiro === ultimo ? primeiro : '';
}

document.querySelectorAll('[data-dia]').forEach((seta) => seta.addEventListener('click', () => {
  escolherDia(somarDias(dias()[0], Number(seta.dataset.dia)));
  abrir();
}));
campoData.addEventListener('change', () => {
  // Enquanto a pessoa digita, a data pode estar incompleta
  if (campoData.value >= '2000-01-01') {
    escolherDia(campoData.value);
    abrir();
  }
});

// ---------- Lista ----------

/** Se os dias escolhidos estiverem vazios, traz junto quantos há nos próximos 30 e o primeiro. */
async function buscarAgenda() {
  const barbeiro = barbeiroId;
  const agenda = await api.agenda(...dias(), barbeiro);
  if (!agenda.total) agenda.proximos = await api.proximos(barbeiro);
  // Alguém cadastrado depois que a página abriu
  if (agenda.agendamentos.some((agendado) => !acharBarbeiro(agendado.barbeiroId))) await buscarBarbeiros();
  return agenda;
}

const vista = () => `${dias()} ${barbeiroId}`;

/** Mostra os dias e o barbeiro escolhidos, e guarda os dois no endereço para abrir direto. */
function abrir() {
  vez++;
  mostrarFiltros();
  const params = new URLSearchParams({ ...(periodo ? { periodo } : { data }), ...(barbeiroId && { barbeiro: barbeiroId }) });
  history.replaceState(null, '', `?${params}`);

  pedida = vista();
  return carregar(lista, {
    texto: 'Carregando a agenda…',
    falha: 'Não deu para mostrar a agenda.',
    manter: pedida === naTela,
    buscar: buscarAgenda,
    mostrar: mostrarAgenda,
  });
}

/** Outra vista entra direto, para folhear rápido. Na mesma, só o que mudou se mexe. */
function mostrarAgenda({ total, valorPrevisto, agendamentos, proximos }) {
  const atualizando = pedida === naTela;
  const trocar = atualizando ? substituir : mostrarConteudo;
  naTela = pedida;
  if (!barbeiroId) desativadosComHorario = agendamentos.map((agendado) => agendado.barbeiroId);
  mostrarFiltros();
  mostrarTotais(total, valorPrevisto);

  const porDia = new Map();
  agendamentos.forEach((agendado) => {
    const dia = agendado.inicio.slice(0, 10);
    porDia.set(dia, [...(porDia.get(dia) ?? []), agendado]);
  });
  const secoes = [...porDia].map(secaoDoDia);
  const atual = atualizando && lista.querySelector('.dias:not(.saiu)');
  if (!agendamentos.length) {
    const vazia = atualizando && lista.querySelector('.estado-vazio:not(.saiu)');
    if (vazia) atualizarVazia(vazia, agendaVazia(proximos));
    else trocar(lista, agendaVazia(proximos));
  } else if (atual) {
    secoes.forEach((nova) => atualizarDia(atual, nova));
    atualizarLinhas(atual, secoes);
  } else {
    trocar(lista, criar('div', { class: 'dias entra' }, secoes));
  }
  destacarNovos();
}

function mostrarTotais(total, valor) {
  const totais = achar('.totais');
  totais.hidden = false;
  totais.replaceChildren(
    criar('span', {}, criar('b', {}, total), total === 1 ? ' agendamento' : ' agendamentos'), ' ',
    criar('span', {}, criar('b', {}, preco(valor)), ' previstos'));
}

/** "Hoje, sexta-feira, 15 de janeiro" */
function nomeDoDia(dia) {
  const perto = dia === hoje() ? 'Hoje, ' : dia === somarDias(hoje(), 1) ? 'Amanhã, ' : '';
  return `${perto}${dataPorExtenso(dia)}`;
}

function agendaVazia({ total, primeiro: proximo }) {
  const [primeiro, ultimo] = dias();
  const escolhido = barbeiros.find(({ id }) => id === barbeiroId);
  const quando = periodo === 'semana' ? 'nos próximos 7 dias' : `em ${dataPorExtenso(primeiro)}`;
  const nome = acharBarbeiro(barbeiroId)?.nome;
  const comQuem = nome ? ` com ${nome}` : '';
  const vazia = listaVazia('cadeira', `Nenhum agendamento${comQuem} ${quando}.`,
    ...(total ? [
      criar('p', {},
        `Há ${total} ${total === 1 ? 'agendamento' : 'agendamentos'}${comQuem} nos próximos 30 dias, ${total === 1 ? '' : 'o primeiro '}${diaEHora(proximo.inicio)}.`),
      botao(total === 1 ? 'Ver o agendamento' : 'Ver o primeiro', () => irPara(proximo, barbeiroId), 'botao'),
    ] : []),
    ultimo >= hoje() && (escolhido || !barbeiroId) && link('Agendar horário', `/agendar.html?${new URLSearchParams({
      ...(escolhido && { barbeiro: escolhido.id }),
      ...(periodo !== 'semana' && { data: primeiro }),
    })}`));
  vazia.dataset.versao = `${vazia.textContent} ${proximo?.id}`;
  return vazia;
}

/** "amanhã, às 14:00" ou "em sexta-feira, 15 de janeiro, às 14:00" */
function diaEHora(inicio) {
  const dia = inicio.slice(0, 10);
  const quando = dia === hoje() ? 'hoje' : dia === somarDias(hoje(), 1) ? 'amanhã' : `em ${dataPorExtenso(dia)}`;
  return `${quando}, às ${hora(inicio)}`;
}

/** Continua vazia, mas os próximos podem ter mudado. Troca só o texto e os botões, sem tirar o foco deles. */
function atualizarVazia(atual, nova) {
  if (atual.dataset.versao === nova.dataset.versao) return;
  const texto = nova.querySelector('.estado-texto');
  const antigo = atual.querySelector('.estado-texto');
  const comFoco = antigo.contains(document.activeElement);
  antigo.replaceWith(texto);
  atual.dataset.versao = nova.dataset.versao;
  if (comFoco) (texto.querySelector('button, a') ?? titulo).focus({ preventScroll: true });
}

function secaoDoDia([dia, agendados]) {
  const nome = nomeDoDia(dia);
  const [primeiro, ultimo] = dias();
  return criar('section', { class: 'dia', 'data-id': dia, 'data-versao': nome },
    criar('h2', { class: 'dia-atual' }, emTrechos(nome)),
    // Num dia só, o pente mostra os horários ocupados. Com vários dias, ele empurraria a lista para baixo.
    primeiro === ultimo && penteDoDia(agendados),
    criar('ul', { class: 'agendados' }, agendados.map(linha)));
}

/** Se o dia já está na tela, atualiza por dentro. A seção continua a mesma. */
function atualizarDia(atual, nova) {
  const dia = [...atual.children].find((secao) => !secao.matches('.saiu') && secao.dataset.versao === nova.dataset.versao);
  if (!dia) return;
  const novoPente = nova.querySelector('.pente');
  if (novoPente) atualizarPente(dia.querySelector('.pente'), novoPente);
  atualizarLinhas(dia.querySelector('.agendados'), [...nova.querySelectorAll('.agendado')]);
}

function penteDoDia(agendados) {
  const ocupados = agendados.map(({ inicio, fim }) => [emMinutos(hora(inicio)), emMinutos(hora(fim))]);
  const mostrados = barbeiros.filter(({ id }) => !barbeiroId || id === barbeiroId);
  return pente({
    inicio: Math.min(...mostrados.map((barbeiro) => emMinutos(barbeiro.inicioExpediente)), ...ocupados.map(([inicio]) => inicio)),
    fim: Math.max(...mostrados.map((barbeiro) => emMinutos(barbeiro.fimExpediente)), ...ocupados.map(([, fim]) => fim)),
    ativo: (minuto) => ocupados.some(([inicio, fim]) => usaODente(minuto, inicio, fim)),
    descricao: `Horários com atendimento: ${agendados.map(({ inicio, fim }) => `${hora(inicio)} às ${hora(fim)}`).join(', ')}`,
  });
}

/** Com o mouse ou o foco na linha, os dentes daquele horário se destacam no pente. */
function realcar({ inicio, fim }, ligar) {
  lista.querySelectorAll('.pente-dentes i').forEach((dente) => {
    dente.classList.toggle('realce', ligar && usaODente(Number(dente.dataset.minuto), emMinutos(hora(inicio)), emMinutos(hora(fim))));
  });
}

const linha = (agendado) => criar('li', {
  class: 'agendado',
  'data-id': agendado.id,
  'data-versao': JSON.stringify(agendado),
  'data-mexe': true,
  onpointerenter: () => realcar(agendado, true),
  onpointerleave: () => realcar(agendado, false),
  onfocusin: () => realcar(agendado, true),
  onfocusout: () => realcar(agendado, false),
},
  criar('span', { class: 'agendado-hora' }, criar('b', {}, hora(agendado.inicio)), `até ${hora(agendado.fim)}`),
  criar('div', { class: 'agendado-cliente' },
    criar('b', {}, agendado.clienteNome),
    criar('span', { class: 'agendado-novo', hidden: true }, 'Novo'),
    criar('a', { href: `tel:+55${agendado.clienteTelefone}`, 'aria-label': `Ligar para ${agendado.clienteNome}, ${telefone(agendado.clienteTelefone)}` },
      telefone(agendado.clienteTelefone))),
  criar('div', { class: 'agendado-servico com-icone' },
    icone(agendado.servicoDesenho),
    criar('span', {}, nomesDosServicos(agendado), criar('small', {}, `com ${agendado.barbeiroNome}`))),
  criar('span', { class: 'agendado-preco' }, preco(agendado.preco)),
  criar('button', {
    type: 'button',
    class: 'botao botao-contorno',
    'aria-label': `Cancelar ${agendado.clienteNome} às ${hora(agendado.inicio)}`,
    onclick: ({ target }) => cancelar(agendado, target.closest('li')),
  }, 'Cancelar'));

async function cancelar(agendado, linhaDele) {
  const { id, clienteNome, barbeiroNome, inicio } = agendado;
  const certeza = await confirmar({
    titulo: 'Cancelar agendamento?',
    texto: `${clienteNome}, ${nomesDosServicos(agendado)} com ${barbeiroNome}, ${dataPorExtenso(inicio.slice(0, 10))} às ${hora(inicio)}. O horário fica livre para outra pessoa e o cancelamento não pode ser desfeito.`,
    acao: 'Cancelar agendamento',
    voltar: 'Manter agendamento',
  });
  if (!certeza) return;
  cancelando = true;
  try {
    await retirar(linhaDele, () => api.cancelar(id));
    fechar(linhaDele);
    novos.delete(id);
    avisar(`Agendamento de ${clienteNome} às ${hora(inicio)} cancelado.`);
  } catch (erro) {
    avisar(`O agendamento não foi cancelado. ${erro.message}`, 'erro');
  } finally {
    cancelando = false;
  }
  // O botão clicado some da lista: o foco volta para o título, sem rolar a página
  titulo.focus({ preventScroll: true });
  abrir();
}

// ---------- Novidades ----------

// Os que chegaram com a página aberta e ainda não foram marcados como vistos
const novos = new Set();
// Os que já existiam ou já foram anunciados. Vazio até a primeira resposta.
let conhecidos;
let buscando = false;
let proximaBusca;

/** Pergunta à API o que chegou, para qualquer dia, e atualiza a lista. Repete a cada 10 segundos, mesmo com a aba ao fundo. */
async function buscarNovidades() {
  if (buscando) return;
  buscando = true;
  clearTimeout(proximaBusca);
  // Passou da meia-noite: "Hoje" agora é outro dia
  if (vista() !== pedida) await abrir();
  const minhaVez = vez;
  try {
    const [recentes, agenda] = await Promise.all([api.recentes(), buscarAgenda()]);
    const chegaram = separarNovos(recentes);
    // Se a lista ainda está abrindo, quem mostra é ela
    const pronta = naTela === pedida || lista.querySelector('.estado-erro');
    if (minhaVez === vez && !cancelando && pronta) mostrarAgenda(agenda);
    destacarNovos();
    anunciar(chegaram);
    mostrarSituacao(true);
  } catch {
    mostrarSituacao(false);
  } finally {
    buscando = false;
    proximaBusca = setTimeout(buscarNovidades, INTERVALO);
  }
}

function separarNovos(recentes) {
  const primeiraVez = !conhecidos;
  conhecidos ??= new Set();
  const chegaram = recentes.filter(({ id, status }) => !primeiraVez && !conhecidos.has(id) && status === 'AGENDADO');
  recentes.forEach(({ id, status }) => {
    conhecidos.add(id);
    if (status !== 'AGENDADO') novos.delete(id);
  });
  chegaram.forEach(({ id }) => novos.add(id));
  return chegaram.sort((a, b) => a.inicio.localeCompare(b.inicio));
}

function anunciar(chegaram) {
  if (!chegaram.length) return;
  const [primeiro] = chegaram;
  const dia = dataPorExtenso(primeiro.inicio.slice(0, 10), { weekday: 'short', day: 'numeric', month: 'short' });
  avisar(chegaram.length === 1
    ? `Novo agendamento: ${primeiro.clienteNome}, ${nomesDosServicos(primeiro)} com ${primeiro.barbeiroNome}, ${dia} às ${hora(primeiro.inicio)}.`
    : `${chegaram.length} novos agendamentos.`,
  'certo', { texto: 'Ver', aoClicar: () => irPara(primeiro) });
  tocar();
}

/** Leva até a linha. Se ela não está na lista, abre o dia dela, com todos os barbeiros ou só com o indicado. */
async function irPara({ id, inicio }, barbeiro = null) {
  const acharLinha = () => lista.querySelector(`.agendado[data-id="${id}"]:not(.saiu)`);
  if (!acharLinha()) {
    escolherDia(inicio.slice(0, 10));
    barbeiroId = barbeiro;
    await abrir();
  }
  const destino = acharLinha();
  if (!destino) {
    // Foi cancelado nesse meio-tempo, e o botão clicado pode ter saído da tela
    if (document.activeElement === document.body) titulo.focus({ preventScroll: true });
    return;
  }
  destino.tabIndex = -1;
  destino.focus({ preventScroll: true });
  destino.scrollIntoView({ block: 'center', behavior: comMovimento() ? 'smooth' : 'instant' });
}

/** Linha dourada, contador no menu e número no título da aba contam a mesma coisa. */
function destacarNovos() {
  lista.querySelectorAll('.agendado').forEach((agendado) => {
    const novo = novos.has(Number(agendado.dataset.id));
    agendado.classList.toggle('recem', novo);
    agendado.querySelector('.agendado-novo').hidden = !novo;
  });
  const total = novos.size;
  const menu = achar('.menu [aria-current]');
  if ((menu.querySelector('.contador')?.dataset.total ?? '0') !== String(total)) {
    menu.replaceChildren('Agenda', ...(total ? [
      criar('span', { class: 'contador', 'data-total': total, 'aria-hidden': 'true' }, total > 99 ? '99+' : total),
      criar('span', { class: 'so-leitor' }, `, ${total} ${total === 1 ? 'novo' : 'novos'}`),
    ] : []));
  }
  const tituloDaAba = document.title.replace(/^\(\d+\) /, '');
  document.title = total ? `(${total}) ${tituloDaAba}` : tituloDaAba;
  achar('[data-vistos]').hidden = !total;
}

achar('[data-vistos]').addEventListener('click', () => {
  novos.clear();
  destacarNovos();
  // O botão clicado some
  titulo.focus({ preventScroll: true });
});

function mostrarSituacao(certo) {
  const aoVivo = achar('[data-ao-vivo]');
  const texto = certo ? 'Novos agendamentos aparecem aqui sozinhos.' : 'O servidor não respondeu, e a lista pode estar desatualizada. Tentando de novo a cada 10 segundos.';
  aoVivo.classList.toggle('falhou', !certo);
  if (aoVivo.textContent !== texto) aoVivo.textContent = texto;
}

// Quem volta para a aba encontra tudo atualizado, porque ao fundo o navegador espaça as buscas
document.addEventListener('visibilitychange', () => {
  if (!document.hidden && naTela) buscarNovidades();
});

// ---------- Som ----------

function mostrarSom() {
  achar('[data-som]').textContent = somLigado() ? 'Desligar som' : 'Ligar som';
  achar('[data-som-bloqueado]').hidden = !somBloqueado();
}

mostrarSom();
aoMudarSom(mostrarSom);
achar('[data-som]').addEventListener('click', trocarSom);
