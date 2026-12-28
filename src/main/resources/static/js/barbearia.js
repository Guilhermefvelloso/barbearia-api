// WhatsApp, endereço e Instagram da barbearia, em todas as páginas. Vêm do application.yml, e o que está vazio não aparece.
// O nome não passa por aqui: ele já vem escrito na página.
import { api } from './api.js';
import { criar, telefone } from './interface.js';

const GUARDADOS = 'barbearia';
const rodape = document.querySelector('.rodape');

// Os da página anterior entram na hora, para o rodapé não mudar na frente de quem está navegando
const antes = ler();
if (antes) mostrar(JSON.parse(antes));
api.barbearia().then((dados) => {
  const agora = JSON.stringify(dados);
  if (agora === antes) return;
  mostrar(dados);
  guardar(agora);
}, () => { /* sem resposta, fica o que já estava */ });

function mostrar({ whatsapp, endereco, instagram }) {
  const contatos = [
    whatsapp && [`https://wa.me/55${whatsapp}`, `WhatsApp ${telefone(whatsapp)}`],
    instagram && [`https://www.instagram.com/${instagram}/`, `Instagram @${instagram}`],
    endereco && [`https://www.google.com/maps/search/?${new URLSearchParams({ api: 1, query: endereco })}`, endereco],
  ].filter(Boolean);
  rodape.querySelector('.contatos')?.remove();
  if (contatos.length) {
    // Em outra aba, para não perder um agendamento pela metade
    rodape.lastElementChild.before(criar('address', { class: 'contatos' }, contatos.map(([href, texto]) =>
      criar('a', { href, target: '_blank', rel: 'noopener' }, texto))));
  }
}

function ler() {
  try { return sessionStorage.getItem(GUARDADOS); } catch { return null; /* navegação privada */ }
}

function guardar(dados) {
  try { sessionStorage.setItem(GUARDADOS, dados); } catch { /* navegação privada: busca em cada página */ }
}
