// Quem entrou na área da barbearia vê Agenda, Cadastros e Sair. Isto é só o menu: quem protege as páginas é o servidor.
import { api } from './api.js';
import { aoVoltar, avisar, mudarDePagina, ocupar } from './interface.js';

const GUARDADO = 'entrou';
const LOGIN = '/entrar.html';

// A resposta da página anterior entra na hora, para o menu não trocar na frente de quem está navegando.
// Na página de login ela já não vale: quem chegou ali perdeu a sessão ou ainda não entrou.
if (ler() && location.pathname !== LOGIN) mostrar(true);

/** Diz se a pessoa já entrou. */
export const sessao = conferir();
aoVoltar(conferir);

document.querySelectorAll('[data-sair]').forEach((botao) => botao.addEventListener('click', () => ocupar(botao, 'Saindo…', sair)));

async function conferir() {
  try {
    const { entrou } = await api.sessao();
    mostrar(entrou);
    guardar(entrou);
    return entrou;
  } catch {
    return false; // sem resposta, o menu fica como já estava
  }
}

async function sair() {
  try {
    await api.sair();
  } catch (erro) {
    avisar(`Não deu para sair. ${erro.message}`, 'erro');
    return;
  }
  guardar(false);
  await mudarDePagina(LOGIN);
}

function mostrar(entrou) {
  document.documentElement.classList.toggle('entrou', entrou);
}

function ler() {
  try { return sessionStorage.getItem(GUARDADO); } catch { return null; /* navegação privada */ }
}

function guardar(entrou) {
  try {
    if (entrou) sessionStorage.setItem(GUARDADO, 'sim');
    else sessionStorage.removeItem(GUARDADO);
  } catch { /* navegação privada: o menu espera a resposta do servidor */ }
}
