// Nome, WhatsApp, endereço e Instagram da barbearia, em todas as páginas. Vêm do application.yml, e o que está vazio não aparece.
import { api } from './api.js';
import { criar, telefone } from './interface.js';

const GUARDADOS = 'barbearia';
const rodape = document.querySelector('.rodape');
let nomeNoTitulo = 'Barbearia';

// Os da página anterior entram na hora, para o nome não trocar na frente de quem está navegando
const antes = ler();
if (antes) mostrar(JSON.parse(antes));
api.barbearia().then((dados) => {
  const agora = JSON.stringify(dados);
  if (agora === antes) return;
  mostrar(dados);
  guardar(agora);
}, () => { /* sem resposta, fica o que já estava */ });

function mostrar({ nome = 'Barbearia', whatsapp, endereco, instagram }) {
  document.querySelectorAll('.marca').forEach((marca) => {
    marca.setAttribute('aria-label', `${nome}, página inicial`);
    marca.querySelector('span').textContent = nome;
  });
  if (document.title.endsWith(nomeNoTitulo)) {
    document.title = document.title.slice(0, -nomeNoTitulo.length) + nome;
    nomeNoTitulo = nome;
  }
  const contatos = [
    whatsapp && [`https://wa.me/55${whatsapp}`, `WhatsApp ${telefone(whatsapp)}`],
    instagram && [`https://www.instagram.com/${instagram}/`, `Instagram @${instagram}`],
    endereco && [`https://www.google.com/maps/search/?${new URLSearchParams({ api: 1, query: endereco })}`, endereco],
  ].filter(Boolean);
  rodape.querySelector('.contatos')?.remove();
  if (contatos.length) {
    // Em outra aba, para não perder um agendamento pela metade
    rodape.append(criar('address', { class: 'contatos' }, contatos.map(([href, texto]) =>
      criar('a', { href, target: '_blank', rel: 'noopener' }, texto))));
  }
}

function ler() {
  try { return sessionStorage.getItem(GUARDADOS); } catch { return null; /* navegação privada */ }
}

function guardar(dados) {
  try { sessionStorage.setItem(GUARDADOS, dados); } catch { /* navegação privada: busca em cada página */ }
}
