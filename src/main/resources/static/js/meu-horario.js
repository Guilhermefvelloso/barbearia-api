import { api } from './api.js';
import { montarBilhete, nomesDosServicos, pegarCodigo, totalDoBilhete } from './horario.js';
import {
  aoVoltar, avisar, botao, conferirTelefone, confirmar, criar, dataPorExtenso, hora, irParaOProximo, link,
  mascararTelefone, mostrarErros, mostrarEstado, ocupar,
} from './interface.js';
import { carimbar, trocarPainel } from './movimento.js';

const achar = (seletor) => document.querySelector(seletor);
const busca = achar('[data-busca]');
const achado = achar('[data-achado]');
const formulario = busca.querySelector('form');
const aviso = formulario.querySelector('[data-aviso]');

mascararTelefone(formulario.elements.telefone);
irParaOProximo(formulario.elements.codigo, formulario.elements.telefone);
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
      trocar(busca, achado, 1);
    } catch (erro) {
      if (!mostrarErros(formulario, erro.campos)) mostrarEstado(aviso, 'erro', erro.message);
    }
  });
});

function voltarParaBusca() {
  formulario.reset();
  aviso.replaceChildren();
  trocar(achado, busca, -1);
}

function trocar(sai, entra, sentido) {
  trocarPainel(sai, entra, sentido, () => {
    if (sai === achado) achado.replaceChildren();
    window.scrollTo(0, 0);
    entra.querySelector('h1').focus({ preventScroll: true });
  });
}

// ---------- Horário ----------

/** O bilhete da confirmação, com o carimbo de como o horário está agora. */
function mostrarHorario(horario, dados) {
  const { status, podeCancelar } = horario;
  const situacao = podeCancelar ? 'Horário marcado' : status === 'CANCELADO' ? 'Cancelado' : 'Já passou';
  achado.classList.toggle('sem-valor', !podeCancelar);
  achado.replaceChildren(...montarBilhete({
    agendado: horario,
    titulo: criar('h1', { id: 'titulo-achado', class: 'carimbo', tabindex: '-1' }, situacao),
    pe: criar('div', { class: 'bilhete-pe' },
      totalDoBilhete('Total', horario.preco),
      criar('div', { class: 'bilhete-acoes' },
        botao('Ver outro horário', voltarParaBusca, 'voltar'),
        podeCancelar
          ? botao('Cancelar horário', ({ target }) => cancelar(horario, dados, target))
          : link('Agendar outro horário', '/agendar.html', 'botao'))),
  }));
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
    const carimbo = achado.querySelector('h1');
    window.scrollTo(0, 0);
    carimbo.focus({ preventScroll: true });
    carimbar(carimbo, achado);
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
