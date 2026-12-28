import { api } from './api.js';
import { sessao } from './area.js';
import { retratar } from './desenhos.js';
import { aoVoltar, mostrarErros, mostrarEstado, mudarDePagina, ocupar } from './interface.js';

const params = new URLSearchParams(location.search);
const formulario = document.querySelector('form');
const { usuario, senha } = formulario.elements;
const botao = formulario.querySelector('[type="submit"]');
const aviso = formulario.querySelector('[data-aviso]');

document.querySelector('.estado-aviso').hidden = params.get('sessao') !== 'acabou';
botao.disabled = false;
retratar(document.querySelector('[data-retrato]'), 'GENERICO');
// No celular, o teclado cobriria a página antes de a pessoa ver onde está
if (matchMedia('(pointer: fine)').matches) usuario.focus();
// Quem usar o aparelho depois não encontra a senha digitada
aoVoltar(() => formulario.reset());
// Quem já entrou, em outra aba ou antes, não precisa digitar de novo
sessao.then((entrou) => entrou && mudarDePagina(destino()));

/** A página que a pessoa tentou abrir. Só vale deste site, para um link de fora não levar a outro lugar depois do login. */
function destino() {
  try {
    const { origin, href } = new URL(params.get('voltar') ?? '/agenda.html', location.origin);
    if (origin === location.origin) return href;
  } catch { /* endereço inválido */ }
  return '/agenda.html';
}

formulario.addEventListener('submit', (evento) => {
  evento.preventDefault();
  aviso.replaceChildren();
  const dados = { usuario: usuario.value.trim(), senha: senha.value };
  if (mostrarErros(formulario, {
    usuario: dados.usuario ? '' : 'Informe o usuário',
    senha: dados.senha ? '' : 'Informe a senha',
  })) return;

  ocupar(botao, 'Entrando…', async () => {
    try {
      await api.entrar(dados);
    } catch (erro) {
      mostrarEstado(aviso, 'erro', erro.message);
      senha.select();
      return;
    }
    await mudarDePagina(destino());
  });
});
