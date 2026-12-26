// Animações com GSAP. Sem ele, ou com "reduzir movimento" ligado, as páginas funcionam paradas.
import { criar } from './interface.js';

export const { gsap, ScrollTrigger, SplitText } = window;
if (gsap) {
  gsap.registerPlugin(...[ScrollTrigger, SplitText].filter(Boolean));
}

const reduzir = window.matchMedia('(prefers-reduced-motion: reduce)');
export const comMovimento = () => Boolean(gsap) && !reduzir.matches;

/** Parte cada palavra em duas metades. Quem usa leitor de tela continua ouvindo o texto inteiro. */
export function cortar(titulo) {
  const texto = titulo.textContent.trim().replace(/\s+/g, ' ');
  const palavras = texto.split(' ').map((palavra) => criar('span', { class: 'palavra' },
    criar('span', { class: 'metade' }, palavra),
    criar('span', { class: 'metade' }, palavra)));
  titulo.replaceChildren(
    criar('span', { class: 'so-leitor' }, texto),
    criar('span', { 'aria-hidden': 'true' }, palavras.flatMap((palavra, i) => (i ? [' ', palavra] : [palavra]))));
  const metades = [...titulo.querySelectorAll('.metade')];
  return { cima: metades.filter((_, i) => i % 2 === 0), baixo: metades.filter((_, i) => i % 2 === 1) };
}

/** As metades chegam de lados opostos e se encaixam. */
export function encaixar({ cima, baixo }, distancia, opcoes = {}) {
  const chegada = { x: 0, autoAlpha: 1, duration: 1, ease: 'expo.out', stagger: 0.07, ...opcoes };
  return gsap.timeline()
    .fromTo(cima, { x: -distancia, autoAlpha: 0 }, chegada)
    .fromTo(baixo, { x: distancia, autoAlpha: 0 }, chegada, 0);
}

// Quanto cada metade se afasta na rolagem, em relação ao tamanho da letra. Mais que isso, o título fica difícil de ler.
const CORTE = 0.05;

/** Deslocamento de uma metade na rolagem, igual para palavras curtas e compridas. `lado` é -1 ou 1. */
export const afastar = (lado) => (_, metade) =>
  (lado * CORTE * 100 * parseFloat(getComputedStyle(metade).fontSize)) / metade.offsetWidth;

let troca;

/** Troca um painel por outro. `sentido` é 1 para avançar e -1 para voltar. */
export function trocarPainel(sai, entra, sentido, aoEntrar) {
  // Se a pessoa for mais rápida que a animação, a troca anterior termina na hora
  troca?.progress(1);
  const mostrar = () => {
    if (sai) sai.hidden = true;
    entra.hidden = false;
    aoEntrar();
  };
  if (!sai || !comMovimento()) {
    mostrar();
    return;
  }
  troca = gsap.timeline()
    .to(sai, { x: -40 * sentido, opacity: 0, duration: 0.17, ease: 'power2.in' })
    .add(() => {
      gsap.set(sai, { clearProps: 'all' });
      mostrar();
    })
    .fromTo(entra, { x: 56 * sentido, opacity: 0 }, { x: 0, opacity: 1, duration: 0.45, ease: 'power3.out', clearProps: 'all' });
}

// ---------- Listas ----------

const SEM_ALTURA = { height: 0, minHeight: 0, marginTop: 0, marginBottom: 0, paddingTop: 0, paddingBottom: 0 };
const INTEIRA = { clipPath: 'inset(0% -1rem)' };
const NO_MEIO = { clipPath: 'inset(50% -1rem)' };

/** A linha se abre a partir de um corte no meio e empurra as de baixo. */
function abrir(linha) {
  if (!comMovimento()) return;
  gsap.timeline({ defaults: { duration: 0.36, ease: 'power3.out' } })
    .from(linha, { ...SEM_ALTURA, clearProps: Object.keys(SEM_ALTURA).join() })
    .fromTo(linha, NO_MEIO, { ...INTEIRA, clearProps: 'clipPath' }, 0);
}

/** Tira o elemento da página: ele some e o espaço se fecha. Enquanto sai, já não recebe clique nem foco. */
function sair(elemento, de, para) {
  if (!comMovimento()) {
    elemento.remove();
    return;
  }
  elemento.inert = true;
  elemento.classList.add('saiu');
  gsap.killTweensOf(elemento);
  gsap.timeline({ onComplete: () => elemento.remove() })
    .fromTo(elemento, de, { ...para, duration: 0.24, ease: 'power2.in' })
    .to(elemento, { ...SEM_ALTURA, duration: 0.24, ease: 'power2.inOut' }, '-=0.1');
}

/** A linha se fecha num corte. */
export const fechar = (linha) => sair(linha, INTEIRA, NO_MEIO);

/** Põe uma linha no lugar da outra. A altura acompanha a mudança. */
export function trocarLinha(atual, nova) {
  const altura = atual.offsetHeight;
  atual.replaceWith(nova);
  if (!comMovimento() || nova.offsetHeight === altura) return;
  gsap.from(nova, { height: altura, minHeight: 0, overflow: 'clip', duration: 0.3, ease: 'power3.out', clearProps: 'height,minHeight,overflow' });
}

/** Põe o conteúdo novo no lugar do que o alvo mostrava, que se apaga. */
export function substituir(alvo, novo) {
  [...alvo.children].forEach((antigo) => {
    if (antigo.matches('.estado-carregando, .estado-erro')) antigo.remove();
    else if (!antigo.matches('.saiu')) sair(antigo, { opacity: 1 }, { opacity: 0 });
  });
  alvo.append(novo);
}

/**
 * Atualiza a lista mexendo só no que mudou: quem saiu se fecha num corte, quem chegou se abre, quem mudou é trocado
 * no lugar e o resto nem pisca. Uma linha aberta para edição fica como está, para não perder o que foi digitado.
 */
export function atualizarLinhas(lista, novas) {
  const atuais = [...lista.children].filter((linha) => !linha.matches('.saiu'));
  const mesma = (nova) => atuais.find((atual) => atual.dataset.id === nova.dataset.id);
  const versao = (linha) => linha.dataset.versao ?? linha.textContent;
  atuais.filter((atual) => !novas.some((nova) => nova.dataset.id === atual.dataset.id)).forEach(fechar);

  let seguinte = null;
  [...novas].reverse().forEach((nova) => {
    let linha = mesma(nova);
    if (!linha) {
      linha = nova;
      linha.classList.add('nova');
      lista.insertBefore(linha, seguinte);
      abrir(linha);
    } else if (!linha.matches('.editando') && versao(linha) !== versao(nova)) {
      trocarLinha(linha, nova);
      linha = nova;
      linha.classList.add('nova');
    }
    // Só muda de lugar quem precisa, porque mover tira o foco e reinicia as animações
    if (proxima(linha) !== seguinte) lista.insertBefore(linha, seguinte);
    seguinte = linha;
  });
}

function proxima(linha) {
  let vizinha = linha.nextElementSibling;
  while (vizinha?.matches('.saiu')) vizinha = vizinha.nextElementSibling;
  return vizinha;
}
