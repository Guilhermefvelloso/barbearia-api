import { api } from './api.js';
import { retratar } from './desenhos.js';
import { detalhes, nomesDosServicos, pegarCodigo } from './horario.js';
import {
  aoVoltar, avisar, botao, conferirTelefone, confirmar, criar, dataPorExtenso, hora, link,
  mascararTelefone, mostrarConteudo, mostrarErros, mostrarEstado, ocupar,
} from './interface.js';
import { trocarPainel } from './movimento.js';

const achar = (seletor) => document.querySelector(seletor);
const busca = achar('[data-busca]');
const achado = achar('[data-achado]');
const conteudo = achado.querySelector('[data-conteudo]');
const formulario = busca.querySelector('form');
const aviso = formulario.querySelector('[data-aviso]');

retratar(achar('[data-retrato]'), 'GENERICO');
mascararTelefone(formulario.elements.telefone);
formulario.elements.codigo.value = pegarCodigo();
// Quem usar o aparelho depois não encontra o horário aberto
aoVoltar(() => !achado.hidden && voltarParaBusca());

// ---------- Busca ----------

/** O código e o telefone ficam só na memória da página, nunca no endereço. */
formulario.addEventListener('submit', (evento) => {
  evento.preventDefault();
  aviso.replaceChildren();
  const dados = {
    codigo: formulario.elements.codigo.value.trim(),
    telefone: formulario.elements.telefone.value.trim(),
  };
  if (mostrarErros(formulario, { codigo: dados.codigo ? '' : 'Informe o código', telefone: conferirTelefone(dados.telefone) })) return;

  ocupar(formulario.querySelector('[type="submit"]'), 'Buscando…', async () => {
    try {
      const horario = await api.meuHorario(dados);
      mostrarHorario(horario, dados);
      trocar(busca, achado, 1, horario.servicoDesenho);
    } catch (erro) {
      if (!mostrarErros(formulario, erro.campos)) mostrarEstado(aviso, 'erro', erro.message);
    }
  });
});

function voltarParaBusca() {
  formulario.reset();
  aviso.replaceChildren();
  trocar(achado, busca, -1, 'GENERICO');
}

function trocar(sai, entra, sentido, desenho) {
  trocarPainel(sai, entra, sentido, () => {
    retratar(achar('[data-retrato]'), desenho);
    if (sai === achado) conteudo.replaceChildren();
    window.scrollTo(0, 0);
    entra.querySelector('h1').focus({ preventScroll: true });
  });
}

// ---------- Horário ----------

function mostrarHorario(horario, dados) {
  const { status, podeCancelar } = horario;
  achado.querySelector('h1').textContent = podeCancelar ? 'Seu horário' : status === 'CANCELADO' ? 'Horário cancelado' : 'Já passou';
  mostrarConteudo(conteudo,
    detalhes(horario),
    criar('div', { class: 'pronto-acoes' },
      podeCancelar
        ? botao('Cancelar horário', ({ target }) => cancelar(horario, dados, target))
        : link('Agendar outro horário', '/agendar.html', 'botao'),
      botao('Ver outro horário', voltarParaBusca)));
}

async function cancelar(horario, dados, botaoDeCancelar) {
  const { barbeiroNome, inicio } = horario;
  const certeza = await confirmar({
    titulo: 'Cancelar horário?',
    texto: `${nomesDosServicos(horario)} com ${barbeiroNome}, ${dataPorExtenso(inicio.slice(0, 10))} às ${hora(inicio)}. O horário fica livre para outra pessoa e o cancelamento não pode ser desfeito.`,
    acao: 'Cancelar horário',
    voltar: 'Manter horário',
  });
  if (!certeza) return;

  const atualizar = (atual) => {
    mostrarHorario(atual, dados);
    achado.querySelector('h1').focus({ preventScroll: true });
  };
  await ocupar(botaoDeCancelar, 'Cancelando…', async () => {
    try {
      atualizar(await api.cancelarMeuHorario(dados));
    } catch (erro) {
      // A barbearia cancelou antes ou a hora já chegou: a tela passa a mostrar como está agora
      const mudou = [409, 422].includes(erro.status);
      avisar(mudou ? erro.message : `Não deu para confirmar o cancelamento. ${erro.message}`, 'erro');
      if (mudou) await api.meuHorario(dados).then(atualizar, () => {});
    }
  });
}
