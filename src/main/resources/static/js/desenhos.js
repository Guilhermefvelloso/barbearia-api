// As fotos e os desenhos dos serviços: qual combina com cada nome, como entram na página e quando se mexem.
import { criar } from './interface.js';
import { trocarFoto } from './movimento.js';

/** Na ordem em que aparecem para escolher. */
export const DESENHOS = [
  ['CORTE', 'Corte'],
  ['BARBA', 'Barba'],
  ['CORTE_E_BARBA', 'Corte e barba'],
  ['SOBRANCELHA', 'Sobrancelha'],
  ['NEVOU', 'Nevou'],
  ['LUZES', 'Luzes'],
  ['GENERICO', 'Outro serviço'],
];

// Vale a primeira regra que servir, por isso "Corte e barba" vem antes de "Barba" e de "Corte".
// São as mesmas regras da migration V4, que escolheu os desenhos dos serviços já cadastrados.
const REGRAS = [
  ['NEVOU', /nevou|nevad|platin|descolor/],
  ['LUZES', /luzes|mecha|reflexo/],
  ['CORTE_E_BARBA', /(corte(?! d[ae] barba)|cabelo).*barb[ao]|barb[ao].*(corte|cabelo)/],
  ['BARBA', /barb[ao]|barbear|bigode|cavanhaque/],
  ['CORTE', /corte|^cabelo|degrad|fade|pezinho/],
  ['SOBRANCELHA', /som?brancelha/],
];

export function sugerirDesenho(nome) {
  const texto = nome.trim().toLowerCase();
  return REGRAS.find(([, regra]) => regra.test(texto))?.[0] ?? 'GENERICO';
}

/** CORTE_E_BARBA fica em corte-e-barba.svg e em corte-e-barba.jpg. */
const nomeDoArquivo = (desenho) => desenho.toLowerCase().replaceAll('_', '-');

/**
 * A foto do tipo do serviço, em dois tamanhos. No celular vai sempre a menor, que chega rápido. No resto, o navegador
 * escolhe a que serve para a `largura` que ela ocupa na tela. Se o arquivo faltar ou não abrir, entra o desenho.
 * O CSS usa o `data-foto` para enquadrar o que importa em cada uma.
 */
export function foto(desenho, largura, loading = 'lazy') {
  const arquivo = `/img/fotos/${nomeDoArquivo(desenho)}`;
  const quadro = criar('span', { class: 'foto noite', 'data-foto': desenho });
  quadro.append(criar('img', {
    alt: '', // o nome do serviço está sempre ao lado
    width: 1000,
    height: 1250,
    loading,
    decoding: 'async',
    onerror: () => quadro.replaceChildren(icone(desenho)),
    sizes: `(max-width: 47.9rem) 1px, (max-height: 29.9rem) 1px, ${largura}`,
    srcset: `${arquivo}-celular.jpg 480w, ${arquivo}.jpg 1000w`,
    src: `${arquivo}.jpg`,
  }));
  return quadro;
}

/** Troca a foto de um lugar que já tem uma. A nova só entra depois de carregada, para não aparecer aos pedaços. */
export async function retratar(lugar, desenho, largura) {
  if (lugar.dataset.desenho === desenho) return;
  lugar.dataset.desenho = desenho;
  const nova = foto(desenho, largura, 'eager');
  // Se ela não abrir, entra o desenho que ficou no lugar
  await nova.querySelector('img').decode().catch(() => {});
  if (lugar.dataset.desenho === desenho) trocarFoto(lugar, nova);
}

const arquivos = new Map();

function buscarArquivo(desenho) {
  if (!arquivos.has(desenho)) {
    const arquivo = `/img/servicos/${nomeDoArquivo(desenho)}.svg`;
    const pedido = fetch(arquivo).then(async (resposta) => {
      if (!resposta.ok) throw new Error(`${arquivo}: ${resposta.status}`);
      return new DOMParser().parseFromString(await resposta.text(), 'image/svg+xml').documentElement;
    });
    pedido.catch(() => arquivos.delete(desenho));
    arquivos.set(desenho, pedido);
  }
  return arquivos.get(desenho);
}

/** O desenho entra como SVG na página, e não como imagem, para cada parte dele poder se mexer. */
export function icone(desenho) {
  const espaco = criar('span', { class: 'icone', 'data-desenho': desenho, 'aria-hidden': 'true' });
  // O lugar já fica reservado. Se o arquivo não vier, sobra só o nome.
  buscarArquivo(desenho).then((svg) => espaco.append(svg.cloneNode(true)), () => espaco.remove());
  return espaco;
}

/** O desenho se mexe uma vez e vai até o fim, mesmo que o mouse saia antes. */
export function mexer(espaco) {
  if (espaco.matches('.mexendo')) return;
  espaco.classList.add('mexendo');
  const movimentos = espaco.getAnimations({ subtree: true }).map(({ finished }) => finished);
  Promise.allSettled(movimentos).then(() => espaco.classList.remove('mexendo'));
}

// Basta o mouse chegar ao cartão, à linha ou ao botão marcado com data-mexe
document.addEventListener('pointerover', ({ target, relatedTarget, pointerType }) => {
  const area = pointerType === 'mouse' && target.closest('[data-mexe]');
  if (area && !area.contains(relatedTarget)) {
    area.querySelectorAll('.icone').forEach(mexer);
  }
});
