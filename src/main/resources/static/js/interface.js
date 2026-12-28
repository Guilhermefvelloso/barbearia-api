// Peças usadas em todas as páginas: elementos, textos, mensagens e o pente de horários.
import { DENTE, intervaloDoPente } from './regras.js';

/** Cria um elemento. Textos entram como texto, nunca como HTML, porque nomes vêm de quem preenche. */
export function criar(tag, atributos = {}, ...filhos) {
  const elemento = document.createElement(tag);
  for (const [nome, valor] of Object.entries(atributos)) {
    if (nome.startsWith('on')) {
      elemento.addEventListener(nome.slice(2), valor);
    } else if (valor !== false && valor != null) {
      elemento.setAttribute(nome, valor === true ? '' : valor);
    }
  }
  elemento.append(...filhos.flat().filter((filho) => filho != null && filho !== false));
  return elemento;
}

// ---------- Datas e valores ----------

const FUSO = 'America/Sao_Paulo';
const reais = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

export const preco = (valor) => reais.format(valor);

export function duracao(minutos) {
  const horas = Math.floor(minutos / 60);
  const resto = minutos % 60;
  if (!horas) return `${resto} min`;
  return resto ? `${horas} h ${resto} min` : `${horas} h`;
}

/** O dia de hoje na barbearia, mesmo que o aparelho esteja em outro fuso. */
export const hoje = () => new Intl.DateTimeFormat('en-CA', { timeZone: FUSO }).format(new Date());

// Meio-dia em UTC: longe da virada do dia em qualquer conta
const emUtc = (data) => new Date(`${data}T12:00:00Z`);

export function somarDias(data, dias) {
  const dia = emUtc(data);
  dia.setUTCDate(dia.getUTCDate() + dias);
  return dia.toISOString().slice(0, 10);
}

/** Confere se a data existe mesmo, porque ela também chega pelo endereço da página. */
export function dataExiste(texto) {
  const dia = emUtc(texto);
  return !Number.isNaN(dia.getTime()) && dia.toISOString().startsWith(`${texto}T`);
}

export const dataPorExtenso = (data, opcoes = { weekday: 'long', day: 'numeric', month: 'long' }) =>
  new Intl.DateTimeFormat('pt-BR', { timeZone: 'UTC', ...opcoes }).format(emUtc(data));

/** "segunda-feira, 28 de dezembro, das 10:00 às 10:30": a linha só quebra depois de uma vírgula. Um telefone não quebra. */
export const emTrechos = (texto) => criar('span', {}, texto.split(', ').flatMap((trecho, i, { length }) =>
  [i > 0 && ' ', criar('span', { class: 'trecho' }, i < length - 1 ? `${trecho},` : trecho)]));

/** (21) 99999-1234 */
export const telefone = (digitos) => digitos.replace(/^(\d{2})(\d{4,5})(\d{4})$/, '($1) $2-$3');

export const hora = (dataHora) => dataHora.slice(11, 16);

export const emMinutos = (horario) => Number(horario.slice(0, 2)) * 60 + Number(horario.slice(3, 5));

/** O dia e a hora de agora na barbearia, escritos como nos agendamentos: "2027-01-15T14:05". */
export const agora = () =>
  `${hoje()}T${new Intl.DateTimeFormat('en-GB', { timeZone: FUSO, hour: '2-digit', minute: '2-digit' }).format(new Date())}`;

// ---------- Mensagens ----------

/** Ocupa o lugar do conteúdo enquanto ele não chega: carregando ou erro. */
export function mostrarEstado(alvo, tipo, texto, ...acoes) {
  alvo.setAttribute('aria-busy', String(tipo === 'carregando'));
  alvo.replaceChildren(criar('div', { class: `estado estado-${tipo}`, role: tipo === 'erro' ? 'alert' : 'status' },
    tipo === 'carregando' && criar('span', { class: 'dentinhos', 'aria-hidden': 'true' }, [1, 2, 3, 4, 5].map(() => criar('i'))),
    criar('p', {}, texto),
    acoes));
}

export function mostrarConteudo(alvo, ...filhos) {
  alvo.setAttribute('aria-busy', 'false');
  alvo.replaceChildren(...filhos.flat());
}

/** Lista sem nada dentro: um desenho, o que falta e o próximo passo. */
export function listaVazia(desenho, texto, ...acoes) {
  return criar('div', { class: 'estado estado-vazio', 'data-desenho': desenho, role: 'status' },
    montarDesenho(desenho),
    criar('div', { class: 'estado-texto entra' }, criar('p', {}, texto), acoes));
}

function montarDesenho(nome) {
  const metade = () => criar('img', { src: `/img/vazio/${nome}.svg`, alt: '', width: 160, height: 160 });
  const desenho = criar('span', { class: 'desenho', 'aria-hidden': 'true' }, metade(), metade());
  // Só aparece quando o arquivo chega. Sem ele, fica o texto.
  desenho.lastElementChild.addEventListener('load', () => desenho.classList.add('carregado'));
  desenho.lastElementChild.addEventListener('error', () => desenho.remove());
  return desenho;
}

const pedidos = new WeakMap();

/**
 * Busca dados e mostra no alvo. Cuida do "carregando" e do erro com "Tentar de novo",
 * e ignora a resposta atrasada se outra busca para o mesmo alvo começou depois.
 * Com `manter`, o que já está na tela fica até a resposta chegar.
 */
export async function carregar(alvo, opcoes) {
  const { texto, falha, buscar, mostrar, acoes, manter } = opcoes;
  const pedido = {};
  pedidos.set(alvo, pedido);
  const valendo = () => pedidos.get(alvo) === pedido;

  alvo.setAttribute('aria-busy', 'true');
  // Só avisa se demorar, para a tela não piscar
  const demora = setTimeout(() => valendo() && !manter && mostrarEstado(alvo, 'carregando', texto), 180);
  let dados;
  try {
    dados = await buscar();
  } catch (erro) {
    if (valendo()) {
      mostrarEstado(alvo, 'erro', `${falha} ${erro.message}`,
        ...(acoes?.(erro) ?? [botao('Tentar de novo', () => carregar(alvo, { ...opcoes, manter: false }))]));
    }
    return;
  } finally {
    clearTimeout(demora);
  }
  if (valendo()) {
    alvo.setAttribute('aria-busy', 'false');
    mostrar(dados);
  }
}

/** Com o botão Voltar, o navegador traz a página como ela estava. `atualizar` busca o que pode ter mudado. */
export const aoVoltar = (atualizar) =>
  window.addEventListener('pageshow', ({ persisted }) => persisted && atualizar());

/** Troca esta página por outra, sem deixá-la no botão Voltar. Nunca responde, para nada mudar na tela até a outra chegar. */
export function mudarDePagina(endereco) {
  location.replace(endereco);
  return new Promise(() => {});
}

export const botao = (texto, aoClicar, classe = 'botao botao-contorno') =>
  criar('button', { type: 'button', class: classe, onclick: aoClicar }, texto);

export const link = (texto, href, classe = 'botao botao-contorno') => criar('a', { href, class: classe }, texto);

const CELULAR = /^\d{2}9\d{8}$/;

/** O telefone do cliente liga com um toque. Se for celular, ao lado há outro que abre a conversa no WhatsApp. */
export const contatoDe = (nome, digitos) => criar('div', { class: 'contato-do-cliente' },
  criar('a', { href: `tel:+55${digitos}`, 'aria-label': `Ligar para ${nome}, ${telefone(digitos)}` }, telefone(digitos)),
  CELULAR.test(digitos) && criar('a', {
    href: `https://wa.me/55${digitos}`, target: '_blank', rel: 'noopener', 'aria-label': `WhatsApp de ${nome}`,
  }, 'WhatsApp'));

/** Atalho que só aparece para quem entrou na área da barbearia. */
export const linkDaArea = (texto, href) => link(texto, href, 'botao botao-contorno so-area');

// Já nasce na página, vazia, para os leitores de tela anunciarem até o primeiro aviso
const avisos = document.body.appendChild(criar('div', { class: 'avisos', role: 'status' }));

/** Aviso rápido no canto da tela, para confirmar o que acabou de acontecer. Com `acao`, ganha um botão e dura mais. */
export function avisar(texto, tipo = 'certo', acao) {
  const aviso = criar('div', { class: `aviso aviso-${tipo}` },
    criar('p', {}, texto),
    acao && botao(acao.texto, () => {
      aviso.remove();
      acao.aoClicar();
    }, 'botao-texto'),
    botao('Fechar', () => aviso.remove(), 'botao-texto'));
  // Um por vez: empilhados, eles cobririam os botões no celular
  avisos.replaceChildren(aviso);
  setTimeout(() => aviso.remove(), tipo === 'erro' || acao ? 12000 : 6000);
}

/** Tira o aviso que não vale mais, porque a pessoa já passou para outra coisa. */
export const calar = () => avisos.replaceChildren();

/** Pergunta antes de uma ação que não dá para desfazer. Resolve com true só se a pessoa confirmar. */
export function confirmar({ titulo, texto, acao, voltar }) {
  return new Promise((responder) => {
    const dialogo = criar('dialog', { class: 'dialogo', 'aria-labelledby': 'dialogo-titulo', 'aria-describedby': 'dialogo-texto' },
      criar('h2', { id: 'dialogo-titulo' }, titulo),
      criar('p', { id: 'dialogo-texto' }, texto),
      criar('div', { class: 'dialogo-acoes' },
        botao(voltar, () => dialogo.close()),
        botao(acao, () => dialogo.close('sim'), 'botao botao-perigo')));
    dialogo.addEventListener('close', () => {
      responder(dialogo.returnValue === 'sim');
      dialogo.remove();
    });
    document.body.append(dialogo);
    dialogo.showModal();
  });
}

// ---------- Formulários ----------

/** Um campo pode ter uma entrada só ou um grupo de opções para marcar. */
function mostrarErro(campo, mensagem) {
  campo.querySelectorAll('input').forEach((entrada) => entrada.setAttribute('aria-invalid', String(Boolean(mensagem))));
  campo.querySelector('.campo-erro').textContent = mensagem;
}

/** Mostra cada erro embaixo do seu campo e leva o foco ao primeiro. Devolve true se houver algum. */
export function mostrarErros(formulario, erros = {}) {
  const campos = [...formulario.querySelectorAll('.campo')];
  const erroDo = (campo) => erros[campo.dataset.campo ?? campo.querySelector('input').name] ?? '';
  campos.forEach((campo) => mostrarErro(campo, erroDo(campo)));
  const primeiro = campos.find(erroDo);
  primeiro?.querySelector('input, button')?.focus();
  return Boolean(primeiro);
}

// O erro some assim que a pessoa começa a corrigir o campo
document.addEventListener('input', ({ target }) => {
  if (target.getAttribute('aria-invalid') === 'true') mostrarErro(target.closest('.campo'), '');
});

export function conferirNome(nome) {
  if (!nome) return 'Informe o nome';
  return nome.length > 100 ? 'Use no máximo 100 caracteres' : '';
}

// O mesmo formato que a API aceita
const TELEFONE = /^\(?\d{2}\)? ?\d{4,5}-?\d{4}$/;

export function conferirTelefone(numero) {
  if (!numero) return 'Informe o telefone';
  return TELEFONE.test(numero) ? '' : 'Use DDD + número, como (21) 99999-1234';
}

const soDigitos = (texto) => texto.replace(/\D/g, '');

function formatarTelefone(digitos) {
  if (digitos.length < 3) return digitos && `(${digitos}`;
  const ddd = digitos.slice(0, 2);
  const numero = digitos.slice(2);
  const corte = numero.length > 8 ? 5 : 4;
  return `(${ddd}) ${numero.slice(0, corte)}${numero.length > corte ? `-${numero.slice(corte)}` : ''}`;
}

/** Põe os parênteses e o hífen enquanto a pessoa digita o telefone. */
export function mascararTelefone(campo) {
  let digitosAntes = 0;
  campo.addEventListener('input', () => {
    const ateOCursor = soDigitos(campo.value.slice(0, campo.selectionStart)).length;
    let digitos = soDigitos(campo.value).replace(/^0+/, '');
    if (digitos.length > 11 && digitosAntes < 11 && digitos.startsWith('55')) {
      digitos = digitos.slice(2); // colado com o código do país
    }
    digitos = digitos.slice(0, 11);
    digitosAntes = digitos.length;
    campo.value = formatarTelefone(digitos);

    // Devolve o cursor ao mesmo número, para dar para corrigir no meio
    let posicao = 0;
    for (let vistos = 0; vistos < ateOCursor && posicao < campo.value.length; posicao++) {
      if (/\d/.test(campo.value[posicao])) vistos++;
    }
    campo.setSelectionRange(posicao, posicao);
  });
}

/** "Próximo" no teclado do celular vai para o outro campo, em vez de enviar pela metade. */
export function irParaOProximo(campo, seguinte) {
  campo.addEventListener('keydown', (evento) => {
    if (evento.key !== 'Enter' || seguinte.value) return;
    evento.preventDefault();
    seguinte.focus();
  });
}

/** No computador, dá para seguir digitando. No celular, o teclado que abre sem ninguém pedir cobre a tela. */
export const comTeclado = () => window.matchMedia('(pointer: fine)').matches;

/** O formulário fica guardado até alguém tocar no botão ao lado do título, que depois serve para cancelar. */
export function guardarFormulario(formulario) {
  const botaoDeAbrir = formulario.parentElement.querySelector('[data-abrir]');
  const texto = [...botaoDeAbrir.childNodes];
  const mudar = (aberto) => {
    formulario.hidden = !aberto;
    botaoDeAbrir.setAttribute('aria-expanded', String(aberto));
    botaoDeAbrir.replaceChildren(...(aberto ? ['Cancelar'] : texto));
  };
  const abrir = () => {
    calar(); // no celular, o aviso anterior cobriria os botões
    mudar(true);
    if (comTeclado()) formulario.querySelector('input').focus();
  };
  const guardar = () => {
    formulario.reset();
    mostrarErros(formulario);
    formulario.querySelector('[data-aviso]').replaceChildren();
    mudar(false);
    botaoDeAbrir.focus({ preventScroll: true });
  };
  botaoDeAbrir.addEventListener('click', () => (formulario.hidden ? abrir() : guardar()));
  formulario.addEventListener('keydown', ({ key }) => key === 'Escape' && guardar());

  /** Depois de cadastrar: no computador, fica aberto para o próximo. No celular, dá lugar à lista. */
  const concluir = () => {
    if (!comTeclado()) {
      guardar();
      return;
    }
    formulario.reset();
    formulario.querySelector('input').focus();
  };
  return { abrir, concluir, botaoDeAbrir };
}

/** Trava o botão enquanto a ação acontece, para um clique duplo não valer duas vezes. */
export async function ocupar(botaoDaAcao, texto, acao) {
  const original = [...botaoDaAcao.childNodes];
  botaoDaAcao.style.minWidth = `${botaoDaAcao.offsetWidth}px`;
  botaoDaAcao.disabled = true;
  botaoDaAcao.textContent = texto;
  try {
    return await acao();
  } finally {
    botaoDaAcao.disabled = false;
    // Se a ação já deu outro texto ao botão, vale o novo
    if (botaoDaAcao.textContent === texto) botaoDaAcao.replaceChildren(...original);
    botaoDaAcao.style.minWidth = '';
  }
}

/** Marca a linha enquanto o servidor confirma a saída dela. Se ele recusar, a linha volta ao normal. */
export async function retirar(linha, acao) {
  linha.classList.add('saindo');
  linha.inert = true;
  try {
    await acao();
  } catch (erro) {
    linha.classList.remove('saindo');
    linha.inert = false;
    throw erro;
  }
}

// ---------- Pente de horários ----------

/** Desenha um intervalo do dia, com um dente a cada meia hora. `ativo` diz quais ficam dourados. */
export function pente({ inicio, fim, ativo, descricao }) {
  const primeiro = Math.floor(inicio / 60) * 60;
  const ultimo = Math.ceil(fim / 60) * 60;
  const total = (ultimo - primeiro) / DENTE;
  const intervalo = intervaloDoPente((ultimo - primeiro) / 60);

  const dentes = [];
  const horas = [];
  for (let i = 0; i <= total; i++) {
    const minuto = primeiro + i * DENTE;
    const cheia = minuto % 60 === 0;
    dentes.push(criar('i', { class: `${cheia ? 'cheia' : ''} ${ativo(minuto) ? 'ativo' : ''}`.trim(), 'data-minuto': minuto }));
    if (cheia) {
      // Em telas estreitas, só as que caem no intervalo
      const extra = ((minuto - primeiro) / 60) % intervalo !== 0;
      horas.push(criar('span', { class: extra && 'extra', style: `left: ${(i / total) * 100}%` }, `${minuto / 60}h`));
    }
  }
  return criar('div', { class: 'pente', role: 'img', 'aria-label': descricao },
    criar('div', { class: 'pente-dentes' }, dentes),
    criar('div', { class: 'pente-horas', 'aria-hidden': 'true' }, horas));
}

/** Pinta o pente que já está na tela como o novo, dente por dente. Se as horas mudaram, troca inteiro. */
export function atualizarPente(atual, novo) {
  const horas = (pente) => pente.querySelector('.pente-horas').textContent;
  if (horas(atual) !== horas(novo)) {
    atual.replaceWith(novo);
    return;
  }
  const dentes = novo.querySelectorAll('.pente-dentes i');
  atual.querySelectorAll('.pente-dentes i').forEach((dente, i) => {
    dente.className = dentes[i].className;
  });
  atual.setAttribute('aria-label', novo.getAttribute('aria-label'));
}
