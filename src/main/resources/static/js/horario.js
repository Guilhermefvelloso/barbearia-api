// Um agendamento como o cliente vê: na revisão, na confirmação e em Meu horário.
import { icone } from './desenhos.js';
import { criar, dataPorExtenso, duracao, emMinutos, emTrechos, hora, preco } from './interface.js';

/** "Corte + Barba", com o serviço principal primeiro. */
export const nomesDosServicos = ({ servicoNome, adicionais }) =>
  [servicoNome, ...adicionais.map(({ nome }) => nome)].join(' + ');

/** O preço de cada um só existe na revisão. Depois de agendado, vale o total, mesmo que o cadastro mude. */
const comDesenho = (nome, desenho, valor) => criar('span', { class: 'com-icone', 'data-mexe': true },
  icone(desenho), criar('span', {}, valor === undefined ? nome : `${nome}, ${preco(valor)}`));

/** Na revisão, `trocar` cria o botão que volta a uma etapa e `contato` traz as linhas de quem vem. */
export function detalhes(agendado, { trocar, contato = [] } = {}) {
  const { servicoNome, servicoDesenho, servicoPreco, adicionais, barbeiroNome, inicio, fim } = agendado;
  const linhas = [
    ['Serviço', 'servico', comDesenho(servicoNome, servicoDesenho, servicoPreco)],
    (adicionais.length > 0 || trocar) && ['Adicionais', 'adicionais', adicionais.length
      ? criar('span', { class: 'varios' }, adicionais.map((outro) => comDesenho(outro.nome, outro.desenho, outro.preco)))
      : 'Nenhum'],
    ['Barbeiro', 'barbeiro', barbeiroNome],
    ['Horário', 'horario', emTrechos(`${dataPorExtenso(inicio.slice(0, 10))}, das ${hora(inicio)} às ${hora(fim)}`)],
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
