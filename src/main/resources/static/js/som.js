// O som de quando chega um agendamento. Começa desligado, e a escolha fica guardada neste navegador.

const CHAVE = 'agenda-som';
let ligado = guardado() === 'sim';
let audio;
let avisarMudanca = () => {};

function guardado() {
  try {
    return localStorage.getItem(CHAVE);
  } catch {
    return null;
  }
}

function guardar(valor) {
  try {
    localStorage.setItem(CHAVE, valor);
  } catch { /* Sem armazenamento, a escolha vale até a página fechar */ }
}

export const somLigado = () => ligado;
export const somBloqueado = () => ligado && audio?.state !== 'running';

/** Chama a função quando o som é ligado, desligado ou liberado pelo navegador. */
export function aoMudarSom(funcao) {
  avisarMudanca = funcao;
}

function preparar() {
  if (!audio) {
    audio = new AudioContext();
    audio.addEventListener('statechange', () => avisarMudanca());
  }
  return audio.resume();
}

if (ligado) preparar();

// O navegador só deixa tocar depois do primeiro clique ou tecla na página
['click', 'keydown'].forEach((tipo) => document.addEventListener(tipo, () => somBloqueado() && preparar()));

/** Precisa ser chamada num clique ou numa tecla. Ao ligar, toca uma vez para a pessoa conferir o volume. */
export async function trocarSom() {
  ligado = !ligado;
  guardar(ligado ? 'sim' : 'nao');
  if (ligado) await preparar();
  avisarMudanca();
  tocar();
}

/** Duas notas curtas, como uma campainha. */
export function tocar() {
  if (!ligado || somBloqueado()) return;
  [[1318.5, 0], [1046.5, 0.14]].forEach(([frequencia, espera]) => {
    const inicio = audio.currentTime + espera;
    const volume = audio.createGain();
    volume.gain.setValueAtTime(0, inicio);
    volume.gain.linearRampToValueAtTime(0.18, inicio + 0.01);
    volume.gain.exponentialRampToValueAtTime(0.001, inicio + 0.45);
    const nota = audio.createOscillator();
    nota.frequency.value = frequencia;
    nota.connect(volume).connect(audio.destination);
    nota.start(inicio);
    nota.stop(inicio + 0.5);
  });
}
