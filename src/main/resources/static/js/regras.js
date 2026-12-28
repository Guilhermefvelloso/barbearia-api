// Contas e regras que não mexem na página. Ficam separadas para os testes conferirem sozinhas (src/test/js).

// ---------- Serviços ----------

/** O que um tipo de serviço já traz dentro. O servidor confere de novo, em Desenho.java. */
const INCLUI = { CORTE_E_BARBA: ['CORTE', 'BARBA'] };

const jaInclui = (um, outro) => Boolean(INCLUI[um.desenho]?.includes(outro.desenho));

/** Diz se os dois podem ir no mesmo agendamento. Vale o tipo do desenho, e não o nome digitado. */
export const combinam = (um, outro) => !jaInclui(um, outro) && !jaInclui(outro, um);

/** Explica por que alguns serviços saíram da lista. Vazio quando nenhum saiu. */
export function porQueSairam(escolhidos, sairam) {
  const frases = [];
  escolhidos.forEach((escolhido) => {
    const dentro = nomesDe(sairam.filter((outro) => jaInclui(escolhido, outro)));
    if (dentro.length) {
      frases.push(`${juntar(dentro)} ${dentro.length > 1 ? 'ficaram de fora porque já estão' : 'ficou de fora porque já está'} em ${escolhido.nome}.`);
    }
  });
  sairam.forEach((saiu) => {
    const dentro = nomesDe(escolhidos.filter((outro) => jaInclui(saiu, outro)));
    if (dentro.length) frases.push(`${saiu.nome} ficou de fora porque já inclui ${juntar(dentro)}.`);
  });
  return frases.join(' ');
}

const nomesDe = (servicos) => servicos.map(({ nome }) => nome);

/** "Corte", "Corte e Barba", "Corte, Barba e Luzes" */
export const juntar = (textos) =>
  (textos.length > 1 ? `${textos.slice(0, -1).join(', ')} e ${textos.at(-1)}` : textos.join());

export const comMaiuscula = (texto) => texto.charAt(0).toUpperCase() + texto.slice(1);

// ---------- Dias da semana ----------

/** Na ordem da semana, com os nomes que o servidor usa. */
export const DIAS_DA_SEMANA = [
  ['SEGUNDA', 'segunda'],
  ['TERCA', 'terça'],
  ['QUARTA', 'quarta'],
  ['QUINTA', 'quinta'],
  ['SEXTA', 'sexta'],
  ['SABADO', 'sábado'],
  ['DOMINGO', 'domingo'],
];

/** "Segunda a sábado, das 09:00 às 18:00" */
export const expediente = ({ dias, inicioExpediente, fimExpediente }) =>
  `${comMaiuscula(diasPorExtenso(dias))}, das ${inicioExpediente} às ${fimExpediente}`;

/** "segunda a sábado", "terça, quinta e sábado", "todos os dias" */
export function diasPorExtenso(dias) {
  if (dias.length === DIAS_DA_SEMANA.length) return 'todos os dias';
  const seguidos = [];
  DIAS_DA_SEMANA.forEach(([dia, nome], i) => {
    if (!dias.includes(dia)) return;
    const ultimo = seguidos.at(-1);
    if (ultimo?.fim === i - 1) Object.assign(ultimo, { fim: i, nomes: [...ultimo.nomes, nome] });
    else seguidos.push({ fim: i, nomes: [nome] });
  });
  return juntar(seguidos.flatMap(({ nomes }) => (nomes.length > 2 ? `${nomes[0]} a ${nomes.at(-1)}` : nomes)));
}

// ---------- Parede de fotos ----------

// Em linhas de 1rem. O título ocupa o começo da primeira coluna, e uma foto precisa de altura para mostrar o serviço.
const TITULO = 13;
const FOTO = 19;

/** As fotos que sobram da divisão vão para estas colunas. Nunca para a primeira, que já tem o título. */
const SOBRAS = { 2: [1], 3: [2, 1], 4: [3, 1, 2] };

/**
 * O lugar de cada foto na grade do Início, no formato do grid-area. As alturas se alternam, e todas as colunas
 * terminam juntas, com qualquer quantidade de serviços.
 */
export function paredeDeFotos(quantas, colunas) {
  const porColuna = Array(colunas).fill(Math.floor(quantas / colunas));
  SOBRAS[colunas].slice(0, quantas % colunas).forEach((coluna) => porColuna[coluna]++);
  const altura = Math.max(quantas > colunas ? 44 : 38, ...porColuna.map((fotos, coluna) => fotos * FOTO + (coluna ? 0 : TITULO)));

  return porColuna.flatMap((fotos, coluna) => {
    const comeco = coluna ? 0 : TITULO;
    const pesos = Array.from({ length: fotos }, (_, i) => ((i + coluna) % 2 ? 4 : 5.5));
    const ate = (i) => pesos.slice(0, i).reduce((soma, peso) => soma + peso, 0);
    const linha = (i) => comeco + Math.round(((altura - comeco) * ate(i)) / ate(fotos)) + 1;
    return pesos.map((_, i) => `${linha(i)} / ${coluna + 1} / ${linha(i + 1)} / ${coluna + 2}`);
  });
}

/** No celular, uma foto de ponta a ponta e duas lado a lado. No fim, nenhuma fica sozinha ao lado de um vazio. */
export const linhaInteira = (i, quantas) => i % 3 === 0 && i !== quantas - 2;

// ---------- Pente de horários ----------

/** Quantos minutos vale cada dente. É o mesmo intervalo dos horários oferecidos, em AgendamentoService.java. */
export const DENTE = 30;

/** Diz se o atendimento usa alguma parte do dente. Um marcado às 09:15, antes dessa regra, aparece no das 09:00. */
export const usaODente = (minuto, inicio, fim) => inicio < minuto + DENTE && fim > minuto;

const CABEM = 6;

/**
 * De quantas em quantas horas o pente mostra o número numa tela estreita. O intervalo é sempre o mesmo.
 * De preferência, um que termine na última hora.
 */
export function intervaloDoPente(horas) {
  const servem = [1, 2, 3, 4, 6].filter((intervalo) => Math.floor(horas / intervalo) + 1 <= CABEM);
  return servem.find((intervalo) => horas % intervalo === 0) ?? servem[0];
}
