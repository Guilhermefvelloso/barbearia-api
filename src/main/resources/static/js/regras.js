// Contas e regras que não mexem na página. Ficam separadas para os testes conferirem sozinhas (src/test/js).

// ---------- Serviços que vão juntos ----------

/** O que um tipo de serviço já traz dentro. O servidor confere de novo, em Desenho.java. */
const INCLUI = { CORTE_E_BARBA: ['CORTE', 'BARBA'] };

/** Os que mudam o cabelo: cada agendamento leva só um. */
const DE_CABELO = ['CORTE', 'CORTE_E_BARBA', 'NEVOU', 'LUZES'];

const jaInclui = (um, outro) => Boolean(INCLUI[um.desenho]?.includes(outro.desenho));
const ehDeCabelo = ({ desenho }) => DE_CABELO.includes(desenho);

/** Diz se os dois podem ir no mesmo agendamento. Vale o tipo do desenho, e não o nome digitado. */
export const combinam = (um, outro) =>
  !jaInclui(um, outro) && !jaInclui(outro, um) && !(ehDeCabelo(um) && ehDeCabelo(outro));

export const fazTudo = (barbeiro, servicos) =>
  servicos.every(({ id }) => barbeiro.servicos.some((servico) => servico.id === id));

/**
 * Quem faz corte e faz barba também faz os dois juntos, mesmo sem marcar. O servidor já manda este serviço na lista do
 * barbeiro (Barbeiro.java). Aqui, a regra serve para o formulário de Cadastros, que ainda não foi enviado.
 */
export const fazOsDois = (servicos) =>
  INCLUI.CORTE_E_BARBA.every((desenho) => servicos.some((servico) => servico.desenho === desenho));

/** "Barba e Corte" ou "Todos os serviços". Para quem faz os dois, o de corte e barba não precisa aparecer. */
export function oQueFaz(barbeiro, catalogo) {
  const { servicos } = barbeiro;
  if (servicos.length && fazTudo(barbeiro, catalogo)) return 'Todos os serviços';
  const semRepetir = servicos.filter(({ desenho }) => desenho !== 'CORTE_E_BARBA' || !fazOsDois(servicos));
  return juntar(semRepetir.map(({ nome }) => nome));
}

/** O que dá para escolher. Com um barbeiro escolhido, só entra o que ele faz, também nos combos e adicionais. */
export const disponivelCom = (barbeiro, catalogo) => (barbeiro
  ? { servicos: catalogo.servicos.filter((servico) => fazTudo(barbeiro, [servico])), barbeiros: [barbeiro] }
  : catalogo);

/**
 * Um link pode pedir o que o barbeiro não faz, e o cadastro pode mudar no meio do caminho. O barbeiro sempre fica:
 * sobra o `servico`, se ele fizer, e o `recado` que explica. Se tudo combina, não devolve nada.
 */
export function oQueNaoCombina(barbeiro, servico, pedidos) {
  const naoFaz = barbeiro ? pedidos.filter((pedido) => !fazTudo(barbeiro, [pedido])) : [];
  if (!naoFaz.length) return null;
  const fica = naoFaz.includes(servico) ? null : servico;
  const convite = !fica && barbeiro.servicos.length ? ', mas você pode escolher um destes serviços' : '';
  return { servico: fica, recado: `${barbeiro.nome} não faz ${naoFaz.map(({ nome }) => nome).join(' nem ')}${convite}.` };
}

// Em centavos, porque para o computador 0,10 + 0,20 não dá 0,30
const centavos = (servicos) => servicos.reduce((soma, { preco }) => soma + Math.round(preco * 100), 0);

export const somar = (servicos) => centavos(servicos) / 100;

// ---------- Combos e adicionais ----------
// O `catalogo` traz os serviços ativos, com preço, e os barbeiros que podem atender.

const doTipo = (desenho, { servicos }) => servicos.filter((servico) => servico.desenho === desenho);
const porPreco = (um, outro) => um.preco - outro.preco;

/** Quanto o combo economiza em relação ao corte e à barba separados. Só vale se um barbeiro fizer os três. */
function economia(combo, [corte, barba], { barbeiros }) {
  const alguemFaz = barbeiros.some((barbeiro) => fazTudo(barbeiro, [combo, corte, barba]));
  return alguemFaz ? Math.max(0, centavos([corte, barba]) - centavos([combo])) / 100 : 0;
}

const comboDe = (par, catalogo) => doTipo('CORTE_E_BARBA', catalogo)
  .filter((combo) => economia(combo, par, catalogo) > 0)
  .sort(porPreco)[0];

/** Com o combo disponível, Corte e Barba não vão separados. O servidor faz a mesma conta. */
export function podemIrJuntos(um, outro, catalogo) {
  const par = um.desenho === 'BARBA' ? [outro, um] : [um, outro];
  const separados = par[0].desenho === 'CORTE' && par[1].desenho === 'BARBA';
  return combinam(um, outro) && !(separados && comboDe(par, catalogo));
}

/** O que cada tipo oferece como adicional. Um serviço de outro tipo pode levar qualquer um. */
const OFERECE = {
  CORTE: ['BARBA', 'SOBRANCELHA', 'GENERICO'],
  BARBA: ['CORTE', 'SOBRANCELHA', 'GENERICO'],
  CORTE_E_BARBA: ['SOBRANCELHA', 'GENERICO'],
  SOBRANCELHA: ['CORTE', 'BARBA', 'GENERICO'],
  NEVOU: ['BARBA', 'SOBRANCELHA', 'GENERICO'],
  LUZES: ['BARBA', 'SOBRANCELHA', 'GENERICO'],
};

export const adicionaisDe = (escolhido, catalogo) => catalogo.servicos.filter((outro) => outro.id !== escolhido.id
  && (OFERECE[escolhido.desenho]?.includes(outro.desenho) ?? true)
  && podemIrJuntos(escolhido, outro, catalogo)
  && catalogo.barbeiros.some((barbeiro) => fazTudo(barbeiro, [escolhido, outro])));

/**
 * Os combos de quem escolheu corte, barba ou sobrancelha. Nenhum é um serviço novo: "Corte + Barba" é o de corte e
 * barba já cadastrado, e o completo leva também a sobrancelha. O `separado` é a soma dos mesmos serviços, um a um.
 */
export function combosDe(escolhido, catalogo) {
  if (!['CORTE', 'BARBA', 'SOBRANCELHA'].includes(escolhido.desenho)) return [];
  const opcoes = (desenho) => (escolhido.desenho === desenho ? [escolhido] : doTipo(desenho, catalogo));
  const pares = opcoes('CORTE').flatMap((corte) => opcoes('BARBA').map((barba) => [corte, barba]));

  const montar = (nome, adicionais) => {
    const quemFaz = { ...catalogo, barbeiros: catalogo.barbeiros.filter((barbeiro) => fazTudo(barbeiro, adicionais)) };
    return pares
      .map((par) => ({ par, servico: comboDe(par, quemFaz) }))
      .filter(({ servico }) => servico)
      .map(({ par, servico }) => ({
        nome,
        servico,
        adicionais,
        preco: somar([servico, ...adicionais]),
        separado: somar([...par, ...adicionais]),
        economia: economia(servico, par, quemFaz),
      }))
      // Com mais de um corte ou barba no cadastro, vale a menor economia, que é verdade para todos
      .sort((um, outro) => um.economia - outro.economia)[0];
  };
  const doisServicos = escolhido.desenho !== 'SOBRANCELHA' && montar('Corte + Barba', []);
  const completo = opcoes('SOBRANCELHA').sort(porPreco)
    .map((sobrancelha) => montar('Corte + Barba + Sobrancelha', [sobrancelha])).find(Boolean);
  return [doisServicos, completo].filter(Boolean);
}

/** Quanto economiza quem leva este serviço, por qualquer caminho. Zero se ele não for um combo. */
export function economiaDe(servico, catalogo) {
  if (servico.desenho !== 'CORTE_E_BARBA') return 0;
  const valores = doTipo('CORTE', catalogo)
    .flatMap((corte) => doTipo('BARBA', catalogo).map((barba) => economia(servico, [corte, barba], catalogo)))
    .filter(Boolean);
  return valores.length ? Math.min(...valores) : 0;
}

/** O que o cartão de um combo anuncia: a economia e quanto custaria separado. Nada, se não houver economia de verdade. */
export function ofertaDe(servico, catalogo) {
  const valor = economiaDe(servico, catalogo);
  return valor ? { economia: valor, separado: somar([servico, { preco: valor }]) } : null;
}

/** As etapas que a pessoa vai ver. Sem nada para acrescentar, ou com um barbeiro só, a pergunta não aparece. */
export const etapasDe = ({ temAdicionais, temBarbeiros }) =>
  ['servico', temAdicionais && 'adicionais', temBarbeiros && 'barbeiro', 'data', 'horario', 'contato'].filter(Boolean);

// ---------- Textos ----------

/** "Corte", "Corte e sobrancelha" e, para o combo de corte e barba, "Corte, barba e sobrancelha" */
export function resumir(servicos) {
  const nomes = servicos.flatMap(({ nome, desenho }) =>
    (servicos.length > 1 && desenho === 'CORTE_E_BARBA' ? nome.split(' e ') : nome));
  return juntar(nomes.map((nome, i) => (i ? comMinuscula(nome) : nome)));
}

/** Uma sigla, como em "SPA dos pés", continua igual. */
export const comMinuscula = (texto) =>
  (/^\p{Lu}\p{Ll}/u.test(texto) ? texto.charAt(0).toLowerCase() + texto.slice(1) : texto);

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
