// Datas fechadas, em Cadastros: feriados e folgas, para a barbearia toda ou para um barbeiro.
import { api } from './api.js';
import { nomesDosServicos } from './horario.js';
import {
  avisar, carregar, criar, dataPorExtenso, emTrechos, hoje, hora, link, mostrarErros, mostrarEstado, ocupar, retirar, telefone,
} from './interface.js';
import { atualizarLinhas, comMovimento, fechar } from './movimento.js';
import { comMaiuscula } from './regras.js';

const secao = document.querySelector('[data-datas]');
const formulario = secao.querySelector('form');
const aviso = formulario.querySelector('[data-aviso]');
const quem = formulario.querySelector('[data-quem]');
const estado = secao.querySelector('[data-estado]');
const lista = secao.querySelector('ul');
const vazia = secao.querySelector('[data-vazia]');
const afetados = secao.querySelector('[data-afetados]');

const COM_ANO = { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' };
const nomeDaData = (data) => comMaiuscula(dataPorExtenso(data, COM_ANO));
const nomeDe = (barbeiro) => barbeiro ?? 'Barbearia toda';

// Os agendamentos em dia fechado que já foram mostrados. Vazio até a primeira resposta.
let conhecidos;

/** Busca as datas e quem está marcado em dia fechado. Se alguém entrou nessa lista agora, avisa. */
export function mostrarFechamento(barbeiros) {
  if (barbeiros) mostrarQuem(barbeiros);
  formulario.elements.data.min = hoje();
  return carregar(estado, {
    texto: 'Carregando as datas fechadas…',
    falha: 'Não deu para mostrar as datas fechadas.',
    manter: Boolean(conhecidos),
    buscar: () => Promise.all([api.datasFechadas(), api.emDiasFechados()]),
    mostrar([datas, agendados]) {
      estado.replaceChildren();
      mostrarDatas(datas);
      mostrarAfetados(agendados);
    },
  });
}

/** "Barbearia toda" e um botão para cada barbeiro. Se a lista mudou, o que já estava marcado continua. */
function mostrarQuem(barbeiros) {
  const versao = JSON.stringify(barbeiros.map(({ id, nome }) => [id, nome]));
  if (quem.dataset.versao === versao) return;
  quem.dataset.versao = versao;
  const marcado = new FormData(formulario).get('barbeiroId') ?? '';
  const existe = barbeiros.some(({ id }) => String(id) === marcado);
  quem.replaceChildren(...[{ id: '', nome: nomeDe() }, ...barbeiros].map(({ id, nome }) => criar('label', { class: 'opcao opcao-texto' },
    criar('input', { type: 'radio', name: 'barbeiroId', value: id, checked: id === '' }),
    criar('span', {}, nome))));
  if (existe) formulario.elements.barbeiroId.value = marcado;
}

// ---------- Datas ----------

function mostrarDatas(datas) {
  const linhas = datas.map(linhaDaData);
  if (conhecidos) atualizarLinhas(lista, linhas);
  else lista.replaceChildren(...linhas);
  vazia.hidden = datas.length > 0;
}

function linhaDaData(fechada) {
  const { id, data, barbeiroNome, motivo } = fechada;
  return criar('li', { class: 'cadastrado', 'data-id': id },
    criar('div', { class: 'cadastrado-dados' },
      criar('b', {}, emTrechos(nomeDaData(data))),
      criar('span', {}, `${nomeDe(barbeiroNome)}${motivo ? `: ${motivo}` : ''}`)),
    criar('div', { class: 'cadastrado-acoes' }, criar('button', {
      type: 'button',
      class: 'botao botao-contorno',
      'aria-label': `Remover ${nomeDaData(data)}, ${nomeDe(barbeiroNome)}`,
      onclick: ({ target }) => reabrir(fechada, target.closest('li')),
    }, 'Remover')));
}

formulario.addEventListener('submit', (evento) => {
  evento.preventDefault();
  aviso.replaceChildren();
  const campos = new FormData(formulario);
  const dados = {
    data: campos.get('data'),
    barbeiroId: Number(campos.get('barbeiroId')) || null,
    motivo: campos.get('motivo').trim() || null,
  };
  const erro = !dados.data ? 'Informe a data' : dados.data < hoje() ? 'Escolha hoje ou um dia depois' : '';
  if (mostrarErros(formulario, { data: erro })) return;

  ocupar(formulario.querySelector('[type="submit"]'), 'Fechando…', async () => {
    try {
      await fecharData(dados);
      formulario.reset();
    } catch (falha) {
      if (!mostrarErros(formulario, falha.campos)) mostrarEstado(aviso, 'erro', falha.message);
    }
  });
});

async function fecharData(dados) {
  const { data } = await api.fecharData(dados);
  avisar(`Data fechada: ${nomeDaData(data)}.`);
  await mostrarFechamento();
}

/** Reabrir não pede certeza, porque dá para desfazer no próprio aviso. */
async function reabrir({ id, data, barbeiroId, motivo }, linha) {
  try {
    await retirar(linha, () => api.reabrirData(id));
    fechar(linha);
    avisar(`Data reaberta: ${nomeDaData(data)}.`, 'certo', {
      texto: 'Desfazer',
      aoClicar: () => fecharData({ data, barbeiroId, motivo })
        .catch((erro) => avisar(`Não deu para fechar de novo. ${erro.message}`, 'erro')),
    });
    // O botão clicado some
    secao.querySelector('h2').focus({ preventScroll: true });
  } catch (erro) {
    avisar(`Não deu para remover. ${erro.message}`, 'erro');
  }
  mostrarFechamento();
}

// ---------- Quem já estava marcado ----------

/** Nada é cancelado sozinho: aqui ficam os clientes com quem a barbearia precisa falar. */
function mostrarAfetados(agendados) {
  const chegaram = agendados.filter(({ id }) => conhecidos && !conhecidos.has(id));
  conhecidos = new Set(agendados.map(({ id }) => id));
  afetados.hidden = !agendados.length;
  afetados.replaceChildren(
    criar('h3', {}, `${quantos(agendados.length)} em dia fechado`),
    criar('p', {}, 'Nada foi cancelado. Combine com cada cliente e, se for preciso, cancele na Agenda.'),
    criar('ul', {}, agendados.map(linhaDoAfetado)));
  if (chegaram.length) {
    avisar(`${quantos(chegaram.length)} em dia que agora está fechado. Nada foi cancelado.`, 'certo', { texto: 'Ver', aoClicar: irParaAfetados });
  }
}

const quantos = (total) => `${total} ${total === 1 ? 'agendamento' : 'agendamentos'}`;

function linhaDoAfetado(agendado) {
  const { clienteNome, clienteTelefone, barbeiroId, barbeiroNome, inicio } = agendado;
  const data = inicio.slice(0, 10);
  return criar('li', {},
    criar('div', {},
      criar('b', {}, emTrechos(`${nomeDaData(data)}, às ${hora(inicio)}`)),
      criar('span', {}, `${clienteNome}, ${nomesDosServicos(agendado)} com ${barbeiroNome}`),
      criar('a', { href: `tel:+55${clienteTelefone}`, 'aria-label': `Ligar para ${clienteNome}, ${telefone(clienteTelefone)}` }, telefone(clienteTelefone))),
    link('Ver na Agenda', `/agenda.html?${new URLSearchParams({ data, barbeiro: barbeiroId })}`));
}

function irParaAfetados() {
  afetados.focus({ preventScroll: true });
  afetados.scrollIntoView({ block: 'center', behavior: comMovimento() ? 'smooth' : 'instant' });
}
