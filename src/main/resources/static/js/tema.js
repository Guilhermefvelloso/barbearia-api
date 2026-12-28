// O botão de sol e lua. O escuro é o padrão, e a escolha fica guardada neste navegador.
// Ao abrir uma página, quem aplica o tema guardado é o script do <head>, antes do primeiro desenho.
import { aoVoltar } from './interface.js';

const GUARDADO = 'tema';
const raiz = document.documentElement;
const botao = document.querySelector('[data-trocar-tema]');
const meta = (nome) => document.querySelector(`meta[name="${nome}"]`);

const estaClaro = () => raiz.dataset.tema === 'claro';

rotular();
botao.addEventListener('click', () => {
  const novo = estaClaro() ? 'escuro' : 'claro';
  guardar(novo);
  // Como na troca de página, o tema antigo se desfaz por cima do novo
  const suave = document.startViewTransition && !matchMedia('(prefers-reduced-motion: reduce)').matches;
  if (suave) document.startViewTransition(() => aplicar(novo));
  else aplicar(novo);
});

// Trocou em outra aba, ou voltou a uma página que o navegador guardou com o tema de antes
window.addEventListener('storage', ({ key }) => key === GUARDADO && aplicarGuardado());
aoVoltar(aplicarGuardado);

function aplicarGuardado() {
  const guardado = ler();
  if (guardado) aplicar(guardado);
}

function aplicar(tema) {
  raiz.dataset.tema = tema;
  meta('color-scheme').content = estaClaro() ? 'light' : 'dark';
  meta('theme-color').content = getComputedStyle(raiz).getPropertyValue('--fundo').trim();
  rotular();
}

/** O nome do botão diz o que ele faz, e não em que tema a página está. */
function rotular() {
  const nome = `Usar o tema ${estaClaro() ? 'escuro' : 'claro'}`;
  botao.setAttribute('aria-label', nome);
  botao.title = nome;
}

function ler() {
  try { return localStorage.getItem(GUARDADO); } catch { return null; /* navegação privada */ }
}

function guardar(tema) {
  try { localStorage.setItem(GUARDADO, tema); } catch { /* navegação privada: vale só nesta página */ }
}
