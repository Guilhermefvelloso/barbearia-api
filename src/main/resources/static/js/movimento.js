// Animações com GSAP. Sem ele, ou com "reduzir movimento" ligado, as páginas funcionam paradas.
import { criar } from './interface.js';

export const { gsap, ScrollTrigger } = window;
if (ScrollTrigger) gsap.registerPlugin(ScrollTrigger);

const reduzir = window.matchMedia('(prefers-reduced-motion: reduce)');
export const comMovimento = () => Boolean(gsap) && !reduzir.matches;

/** Um brilho de latão passa pelas letras, como nos botões. O texto não sai do lugar e continua legível o tempo todo. */
export function brilhar(titulo, opcoes = {}) {
  const letras = titulo.querySelector('.letras') ?? criar('span', { class: 'letras' }, ...titulo.childNodes);
  titulo.append(letras);
  return gsap.fromTo(letras, { backgroundPosition: '100% 0' }, {
    backgroundPosition: '0% 0',
    duration: 1,
    ease: 'power1.inOut',
    overwrite: true,
    onStart: () => letras.classList.add('brilhando'),
    onComplete: () => letras.classList.remove('brilhando'),
    ...opcoes,
  });
}

/** A foto nova aparece por cima da anterior, que só sai no fim. */
export function trocarFoto(lugar, nova) {
  const anteriores = [...lugar.children];
  const limpar = () => anteriores.forEach((anterior) => anterior.remove());
  lugar.append(nova);
  if (!anteriores.length || !comMovimento()) {
    limpar();
    return;
  }
  gsap.fromTo(nova, { opacity: 0, scale: 1.05 },
    { opacity: 1, scale: 1, duration: 0.5, ease: 'power2.out', clearProps: 'all', onComplete: limpar });
}

/** O carimbo desce de uma vez e o bilhete acusa a batida. Depois aparece o que ele liberou, se houver. */
export function carimbar(carimbo, bilhete, depois) {
  if (!comMovimento()) return;
  const batida = gsap.timeline()
    .from(carimbo, { scale: 1.9, rotation: 5, opacity: 0, duration: 0.26, ease: 'power3.in', clearProps: 'all' })
    .fromTo(bilhete, { y: 5 }, { y: 0, duration: 0.3, ease: 'back.out(4)', clearProps: 'all' });
  if (depois) batida.from(depois, { y: 14, opacity: 0, duration: 0.3, ease: 'power2.out', clearProps: 'all' }, '<');
}

/** O valor que mudou entra de baixo, no lugar do anterior. */
export function mudarValor(alvo, texto) {
  if (alvo.textContent === texto) return;
  alvo.textContent = texto;
  if (comMovimento()) {
    gsap.fromTo(alvo, { yPercent: 28, opacity: 0 },
      { yPercent: 0, opacity: 1, duration: 0.26, ease: 'power2.out', overwrite: true, clearProps: 'all' });
  }
}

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
const INTEIRA = { clipPath: 'inset(0% -2rem)' };
const NO_MEIO = { clipPath: 'inset(50% -2rem)' };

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
