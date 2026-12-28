// Um agendamento como o cliente vê: o bilhete da revisão, da confirmação e de Meu horário.
import { foto } from './desenhos.js';
import { criar, dataPorExtenso, emTrechos, hora, preco } from './interface.js';
import { comMaiuscula, juntar } from './regras.js';

/** "Corte + Barba", com o serviço principal primeiro. */
export const nomesDosServicos = ({ servicoNome, adicionais }) =>
  [servicoNome, ...adicionais.map(({ nome }) => nome)].join(' + ');

/** "Quarta, 30 de dezembro, às 17:00" */
export const quando = (inicio) => {
  const dia = dataPorExtenso(inicio.slice(0, 10)).replace('-feira', '');
  return `${comMaiuscula(dia)}, às ${hora(inicio)}`;
};

/**
 * O bilhete: de um lado a foto com o nome do serviço e, depois do picote, o que foi marcado. O `titulo` e o `pe`
 * mudam com a situação: a pergunta e os botões na revisão, o carimbo e o `codigo` depois de agendar.
 * Na revisão, `trocas` traz os botões que levam a cada etapa, e `contato`, as linhas de quem vem.
 */
export function montarBilhete({ agendado, titulo, codigo, pe, contato = [], trocas = {} }) {
  const { servicoNome, servicoDesenho, adicionais, barbeiroNome, inicio } = agendado;
  const itens = [
    ['Quando', emTrechos(quando(inicio)), trocas.quando],
    ['Barbeiro', barbeiroNome, trocas.barbeiro],
    (adicionais.length > 0 || trocas.adicionais) && [
      adicionais.length > 1 ? 'Adicionais' : 'Adicional',
      juntar(adicionais.map(({ nome }) => nome)) || 'Nenhum',
      trocas.adicionais,
    ],
    ...contato,
  ].filter(Boolean);
  return [
    criar('div', { class: 'bilhete-foto noite' },
      foto(servicoDesenho, 'max(38vw, 45rem)', 'eager'),
      criar('div', { class: 'bilhete-servico' }, criar('p', {}, servicoNome), trocas.servico)),
    criar('div', { class: 'bilhete-corpo' },
      titulo,
      codigo,
      criar('dl', { class: 'bilhete-itens' }, itens.map(([rotulo, valor, trocar]) => criar('div', {},
        criar('dt', {}, rotulo), criar('dd', {}, valor), trocar && criar('dd', { class: 'trocas' }, trocar)))),
      pe),
  ];
}

export const totalDoBilhete = (rotulo, valor) => criar('p', { class: 'bilhete-total' }, rotulo, ' ', criar('b', {}, preco(valor)));

// ---------- Código ----------

const CODIGO = 'codigo-do-horario';

/** Leva o código até Meu horário, para a pessoa não digitar de novo. O telefone ela sempre informa. */
export function levarCodigo(codigo) {
  try { sessionStorage.setItem(CODIGO, codigo); } catch { /* navegação privada: a pessoa digita */ }
}

/** Vale uma vez só, para não sobrar para a próxima pessoa no mesmo aparelho. */
export function pegarCodigo() {
  try {
    const codigo = sessionStorage.getItem(CODIGO);
    sessionStorage.removeItem(CODIGO);
    return codigo ?? '';
  } catch {
    return '';
  }
}
