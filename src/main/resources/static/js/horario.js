// Um agendamento como o cliente vê: na revisão, na confirmação e em Meu horário.
import { icone } from './desenhos.js';
import { criar, dataPorExtenso, duracao, emMinutos, hora, preco } from './interface.js';

/** "Corte + Barba", com o serviço principal primeiro. */
export const nomesDosServicos = ({ servicoNome, adicionais }) =>
  [servicoNome, ...adicionais.map(({ nome }) => nome)].join(' + ');

const comDesenho = (nome, desenho) =>
  criar('span', { class: 'com-icone', 'data-mexe': true }, icone(desenho), criar('span', {}, nome));

/** Na revisão, `trocar` cria o botão que volta a uma etapa e `contato` traz as linhas de quem vem. */
export function detalhes(agendado, { trocar, contato = [] } = {}) {
  const { servicoNome, servicoDesenho, adicionais, barbeiroNome, inicio, fim } = agendado;
  const linhas = [
    ['Serviço', 'servico', comDesenho(servicoNome, servicoDesenho)],
    (adicionais.length > 0 || trocar) && ['Adicionais', 'adicionais', adicionais.length
      ? criar('span', { class: 'varios' }, adicionais.map(({ nome, desenho }) => comDesenho(nome, desenho)))
      : 'Nenhum'],
    ['Barbeiro', 'barbeiro', barbeiroNome],
    ['Horário', 'horario', `${dataPorExtenso(inicio.slice(0, 10))}, das ${hora(inicio)} às ${hora(fim)}`],
    ['Total', null, `${duracao(emMinutos(hora(fim)) - emMinutos(hora(inicio)))}, ${preco(agendado.preco)}`],
    ...contato,
  ];
  return criar('dl', { class: 'revisao' }, linhas.filter(Boolean).map(([rotulo, etapa, valor]) => criar('div', {},
    criar('dt', {}, rotulo),
    criar('dd', {}, valor, etapa && trocar?.(etapa, rotulo)))));
}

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
