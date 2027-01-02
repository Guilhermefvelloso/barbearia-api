import { api } from './api.js';
import { foto } from './desenhos.js';
import { aoVoltar, carregar, criar, emMinutos, emTrechos, linkDaArea, listaVazia, mostrarConteudo, pente, preco } from './interface.js';
import { brilhar, comMovimento, gsap, ScrollTrigger } from './movimento.js';
import { expediente, linhaInteira, ofertaDe, oQueFaz, paredeDeFotos } from './regras.js';

const raiz = document.documentElement;
const achar = (seletor) => document.querySelector(seletor);

// O GSAP desfaz tudo sozinho se a pessoa ligar "reduzir movimento" com a página aberta
const movimento = gsap?.matchMedia();
const animar = (preparar) => movimento?.add('(prefers-reduced-motion: no-preference)', preparar);

// O que cada seção mostra agora
const mostrados = new Map();

// No celular, a barra com o botão de agendar aparece quando nenhum destes está na tela
const jaTemBotao = vigiarOBotao();

// As duas seções precisam dos serviços. Quem pede ao mesmo tempo recebe a mesma resposta.
let pedidoDosServicos = null;
const buscarServicos = () => (pedidoDosServicos ??= api.servicos().finally(() => { pedidoDosServicos = null; }));
const buscarBarbeiros = () => Promise.all([api.barbeiros(), buscarServicos()]);

// A economia do combo depende de quem faz os serviços, e os barbeiros podem chegar depois da parede de fotos
let quemAtende = [];

prepararTopo();
prepararAbertura();
mostrarServicos();
mostrarBarbeiros();
prepararFecho();
prepararFilme();

aoVoltar(() => {
  conferir(buscarServicos, mostrarServicos);
  conferir(buscarBarbeiros, mostrarBarbeiros);
});

// Quando chega conteúdo e a página muda de altura, os gatilhos da rolagem são recalculados
if (ScrollTrigger) {
  new ResizeObserver(() => ScrollTrigger.refresh(true)).observe(achar('main'));
}

/** Redesenha a seção só se os cadastros mudaram enquanto a página estava guardada. */
async function conferir(buscar, mostrar) {
  const agora = await buscar().catch(() => null);
  if (agora && JSON.stringify(agora) !== mostrados.get(mostrar)) mostrar();
}

/** Em cima do filme, o topo é sempre escuro. Depois dele, segue o tema da página. */
function prepararTopo() {
  const topo = achar('.topo');
  const abertura = achar('.abertura');
  const pintar = () => {
    topo.classList.toggle('solido', window.scrollY > 40);
    topo.classList.toggle('noite', window.scrollY < abertura.offsetHeight - topo.offsetHeight);
  };
  window.addEventListener('scroll', pintar, { passive: true });
  pintar();
}

function vigiarOBotao() {
  const barra = achar('.barra-agendar');
  const naTela = new Set();
  const vigia = new IntersectionObserver((entradas) => {
    entradas.forEach(({ target, isIntersecting }) => naTela[isIntersecting ? 'add' : 'delete'](target));
    barra.classList.toggle('a-mostra', !naTela.size);
  });
  document.querySelectorAll('.abertura-acao .botao, .fecho, .rodape').forEach((parte) => vigia.observe(parte));
  return vigia;
}

// ---------- Vídeo ----------

/** O vídeo é o que mais pesa na página: espera todo o resto e só vem sozinho se a internet mostrou que dá conta. */
function internetBoa() {
  const { connection: internet } = navigator;
  if (internet?.saveData || /2g|3g/.test(internet?.effectiveType)) return false;
  // Nem todo navegador diz como está a internet: vale também o tempo que a página levou para chegar
  const [pagina] = performance.getEntriesByType('navigation');
  return !pagina || pagina.loadEventStart < 3000;
}

/** Roda sozinho, mas para fora da tela. Com "reduzir movimento" ou internet lenta, fica só a capa. */
async function prepararFilme() {
  if (document.readyState !== 'complete') await new Promise((pronta) => window.addEventListener('load', pronta, { once: true }));

  const filme = achar('.abertura-filme');
  const video = filme.querySelector('video');
  const controle = achar('.filme-controle');
  let rodar = comMovimento() && internetBoa();
  let naTela = true;

  const atualizar = () => {
    if (rodar && naTela) {
      video.play().catch(({ name }) => {
        // O navegador pode impedir, por exemplo no modo de pouca bateria: a capa continua
        if (name === 'NotAllowedError') {
          rodar = false;
          rotular();
        }
      });
    } else {
      video.pause();
    }
    rotular();
  };
  const rotular = () => {
    controle.classList.toggle('parado', !rodar);
    controle.firstElementChild.textContent = rodar ? 'Pausar vídeo' : 'Rodar vídeo';
  };

  video.addEventListener('playing', () => filme.classList.add('rodando'));
  // Sem o arquivo do vídeo, a capa fica e o botão não tem o que fazer
  video.lastElementChild.addEventListener('error', () => controle.remove());
  controle.hidden = false;
  controle.addEventListener('click', () => {
    rodar = !rodar;
    atualizar();
  });
  new IntersectionObserver(([entrada]) => {
    naTela = entrada.isIntersecting;
    atualizar();
  }).observe(filme);
}

// ---------- Abertura ----------

/** O texto já está pronto por trás da cortina, que se abre pelo CSS. Aqui, um brilho passa pelo título. */
function prepararAbertura() {
  animar(() => {
    brilhar(achar('#titulo'), { duration: 1.5, delay: raiz.classList.contains('com-cortina') ? 0.5 : 0 });

    // Ao rolar, o vídeo desce mais devagar que a página
    gsap.timeline({ defaults: { ease: 'none' }, scrollTrigger: { trigger: '.abertura', start: 'top top', end: 'bottom top', scrub: true } })
      .to('.abertura-filme', { yPercent: 16 }, 0)
      .to('.abertura-texto', { yPercent: -14 }, 0);
  });
}

/** O desenho da lista vazia só se encaixa quando a pessoa chega nele. */
function mostrarVazia(alvo, vazia) {
  mostrarConteudo(alvo, vazia);
  animar(() => {
    vazia.classList.add('esperando');
    const chegar = () => vazia.classList.remove('esperando');
    ScrollTrigger.create({ trigger: vazia, start: 'top 86%', once: true, onEnter: chegar });
    return chegar;
  });
}

// ---------- Serviços ----------

function mostrarServicos() {
  const alvo = achar('[data-servicos]');
  carregar(alvo, {
    texto: 'Carregando os serviços…',
    falha: 'Não deu para mostrar os serviços.',
    buscar: buscarServicos,
    mostrar(servicos) {
      mostrados.set(mostrarServicos, JSON.stringify(servicos));
      achar('[data-convite]').hidden = !servicos.length;
      if (!servicos.length) {
        mostrarVazia(alvo, listaVazia('tesoura', 'Nenhum serviço cadastrado ainda.', linkDaArea('Cadastrar serviço', '/cadastros.html')));
        return;
      }
      mostrarConteudo(alvo, parede(servicos));
      anunciarOfertas(servicos);
      animarPlacas(alvo.querySelectorAll('.placa'));
    },
  });
}

/** A parede de fotos. Cada tela usa o número de colunas que cabe nela, e o título ocupa o começo da primeira. */
function parede(servicos) {
  const quantos = servicos.length;
  const media = Math.min(3, Math.max(2, quantos));
  const larga = quantos > 5 ? 4 : media;
  const [em2, emMedia, emLarga] = [2, media, larga].map((colunas) => paredeDeFotos(quantos, colunas));
  achar('.servicos').style = `--media: ${media}; --larga: ${larga}`;
  // O role volta a dizer aos leitores de tela que é uma lista, porque na parede o ul não tem caixa própria
  return criar('ul', { class: 'parede', role: 'list' }, servicos.map((servico, i) => {
    return criar('li', {
      class: linhaInteira(i, quantos) && 'linha-inteira',
      style: `--em-2: ${em2[i]}; --em-media: ${emMedia[i]}; --em-larga: ${emLarga[i]}`,
    }, placa(servico, `(max-width: 60rem) 45vw, (max-width: 80rem) calc(100vw / ${media}), calc(100vw / ${larga})`));
  }));
}

const maiorPalavra = (nome) => Math.max(...nome.split(/\s+/).map((palavra) => palavra.length));

function placa(servico, largura) {
  return criar('a', { class: 'placa noite', 'data-mexe': true, 'data-servico': servico.id, href: `/agendar.html?servico=${servico.id}` },
    foto(servico.desenho, largura),
    criar('div', { class: 'placa-texto' },
      // A letra cresce até a maior palavra ocupar a largura da placa
      criar('h3', { class: 'letreiro', style: `--letras: ${maiorPalavra(servico.nome)}` }, servico.nome),
      criar('p', { class: 'placa-dados' },
        criar('span', { class: 'placa-valor' }, criar('span', { class: 'placa-preco' }, preco(servico.preco))), ' ',
        criar('span', { class: 'placa-agendar' }, 'Agendar'))));
}

/** O combo mostra quanto custaria separado e quanto economiza, como no Agendar. */
function anunciarOfertas(servicos) {
  servicos.forEach((servico) => {
    const elemento = achar(`.placa[data-servico="${servico.id}"]`);
    if (!elemento) return;
    elemento.querySelectorAll('[data-oferta]').forEach((parte) => parte.remove());
    const oferta = ofertaDe(servico, { servicos, barbeiros: quemAtende });
    if (!oferta) return;
    elemento.querySelector('.placa-valor').append(criar('span', { class: 'placa-riscado', 'data-oferta': true },
      criar('span', { class: 'so-leitor' }, ' em vez de '), criar('s', {}, preco(oferta.separado))));
    elemento.append(criar('span', { class: 'selo', 'data-oferta': true }, `Economize ${preco(oferta.economia)}`));
  });
}

function animarPlacas(placas) {
  animar(() => {
    // Cada placa se abre a partir de um corte no meio
    gsap.set(placas, { clipPath: 'inset(50% 0% 50% 0%)' });
    ScrollTrigger.batch(placas, {
      start: 'top 90%',
      once: true,
      onEnter: (grupo) => gsap.to(grupo, { clipPath: 'inset(0% 0% 0% 0%)', duration: 0.9, ease: 'expo.inOut', stagger: 0.09, clearProps: 'clipPath' }),
    });
  });
  movimento?.add('(prefers-reduced-motion: no-preference) and (hover: hover) and (pointer: fine)', () => {
    const desligar = [...placas].map(reagirAoMouse);
    return () => desligar.forEach((parar) => parar());
  });
}

/** O mouse inclina a placa e move o brilho. */
function reagirAoMouse(elemento) {
  const suave = { duration: 0.5, ease: 'power3.out' };
  const inclinarX = gsap.quickTo(elemento, 'rotationX', suave);
  const inclinarY = gsap.quickTo(elemento, 'rotationY', suave);

  const mover = (evento) => {
    const area = elemento.getBoundingClientRect();
    const x = (evento.clientX - area.left) / area.width;
    const y = (evento.clientY - area.top) / area.height;
    elemento.style.setProperty('--luz-x', `${x * 100}%`);
    elemento.style.setProperty('--luz-y', `${y * 100}%`);
    inclinarX((0.5 - y) * 4);
    inclinarY((x - 0.5) * 5);
  };
  const soltar = () => {
    elemento.style.removeProperty('--luz-x');
    elemento.style.removeProperty('--luz-y');
    [inclinarX, inclinarY].forEach((voltar) => voltar(0));
  };
  elemento.addEventListener('pointermove', mover);
  elemento.addEventListener('pointerleave', soltar);
  return () => {
    elemento.removeEventListener('pointermove', mover);
    elemento.removeEventListener('pointerleave', soltar);
  };
}

// ---------- Barbeiros ----------

function mostrarBarbeiros() {
  const alvo = achar('[data-barbeiros]');
  const topo = achar('.barbeiros-topo');
  carregar(alvo, {
    texto: 'Carregando os barbeiros…',
    falha: 'Não deu para mostrar os barbeiros.',
    buscar: buscarBarbeiros,
    mostrar([barbeiros, servicos]) {
      mostrados.set(mostrarBarbeiros, JSON.stringify([barbeiros, servicos]));
      quemAtende = barbeiros;
      anunciarOfertas(servicos);
      const quantos = ['nenhum', 'um', 'dois'][barbeiros.length] ?? 'varios';
      alvo.parentElement.dataset.quantos = quantos;
      alvo.before(topo);
      achar('#titulo-barbeiros').textContent = quantos === 'um' ? 'Barbeiro' : 'Barbeiros';
      // Os pentes só precisam de explicação quando dá para comparar
      achar('[data-legenda]').hidden = barbeiros.length < 2;
      if (!barbeiros.length) {
        mostrarVazia(alvo, listaVazia('jaleco', 'Nenhum barbeiro cadastrado ainda.', linkDaArea('Cadastrar barbeiro', '/cadastros.html')));
        return;
      }
      // Todos no mesmo eixo de horas, para dar para comparar
      const inicio = Math.min(...barbeiros.map((barbeiro) => emMinutos(barbeiro.inicioExpediente)));
      const fim = Math.max(...barbeiros.map((barbeiro) => emMinutos(barbeiro.fimExpediente)));
      const lista = criar('ul', {}, barbeiros.map((barbeiro) => cartaoDoBarbeiro(barbeiro, { servicos, inicio, fim, quantos })));
      mostrarConteudo(alvo, quantos === 'um' ? comFoto(topo, lista) : quantos === 'dois' ? lista : criar('div', { class: 'papel' }, lista));
      const botao = quantos === 'um' && lista.querySelector('.botao');
      if (botao) jaTemBotao.observe(botao);
      animarPentes(alvo.querySelectorAll('.barbeiro'));
    },
  });
}

/** O bilhete do barbeiro que trabalha sozinho. O título da seção vai para cima da foto. */
const comFoto = (topo, lista) => criar('div', { class: 'barbeiro-unico papel' },
  criar('div', { class: 'barbeiro-foto noite' },
    foto('GENERICO', '41vw'),
    topo),
  lista);

function cartaoDoBarbeiro(barbeiro, { servicos, inicio, fim, quantos }) {
  const { id, nome } = barbeiro;
  const quando = expediente(barbeiro);
  const entra = emMinutos(barbeiro.inicioExpediente);
  const sai = emMinutos(barbeiro.fimExpediente);
  const sozinho = quantos === 'um';
  return criar('li', { class: `barbeiro ${quantos === 'dois' ? 'papel' : ''}`.trim() },
    criar('div', { class: 'barbeiro-dados', style: `--letras: ${maiorPalavra(nome)}` },
      criar('div', {},
        criar('h3', {}, nome),
        criar('p', { class: 'barbeiro-faz' }, oQueFaz(barbeiro, servicos) || 'Sem serviços no momento'),
        criar('p', {}, emTrechos(quando))),
      pente({ inicio, fim, ativo: (minuto) => minuto >= entra && minuto <= sai, descricao: `Expediente: ${quando}` }),
      // Sem nenhum serviço ativo, não há o que agendar. Na lista, o lugar do botão fica vazio, para os pentes se alinharem.
      barbeiro.servicos.length > 0 ? criar('a', {
        class: sozinho ? 'botao botao-grande' : 'botao botao-contorno',
        href: `/agendar.html?barbeiro=${id}`,
        'aria-label': `Agendar com ${nome}`,
      }, sozinho ? `Agendar com ${nome.split(' ')[0]}` : 'Agendar')
        : quantos === 'varios' && criar('span', { class: 'botao botao-contorno sem-botao', 'aria-hidden': 'true' }, 'Agendar')));
}

function animarPentes(linhas) {
  animar(() => {
    linhas.forEach((linha) => gsap.from(linha.querySelectorAll('.pente-dentes i'), {
      scaleY: 0,
      duration: 0.7,
      ease: 'back.out(1.6)',
      stagger: { amount: 0.65 },
      scrollTrigger: { trigger: linha, start: 'top 84%', once: true },
    }));
  });
  movimento?.add('(prefers-reduced-motion: no-preference) and (hover: hover) and (pointer: fine)', () => {
    const desligar = [...linhas].map((linha) => pentearComOMouse(linha.querySelector('.pente-dentes')));
    return () => desligar.forEach((parar) => parar());
  });
}

/** Os dentes perto do mouse esticam, como se o pente passasse ali. */
function pentearComOMouse(area) {
  const dentes = [...area.children].map((dente) => ({
    esticar: gsap.quickTo(dente, 'scaleY', { duration: 0.35, ease: 'power3.out' }),
    // Os dentes das horas cheias já chegam perto do número
    sobra: dente.classList.contains('cheia') ? 0.1 : 0.5,
  }));
  const mover = (evento) => {
    const { left, width } = area.getBoundingClientRect();
    dentes.forEach(({ esticar, sobra }, i) => {
      const distancia = evento.clientX - left - (i / (dentes.length - 1)) * width;
      esticar(1 + sobra * Math.exp(-((distancia / 46) ** 2)));
    });
  };
  const soltar = () => dentes.forEach(({ esticar }) => esticar(1));
  area.addEventListener('pointermove', mover);
  area.addEventListener('pointerleave', soltar);
  return () => {
    area.removeEventListener('pointermove', mover);
    area.removeEventListener('pointerleave', soltar);
  };
}

// ---------- Fecho ----------

function prepararFecho() {
  animar(() => {
    gsap.fromTo('.fecho-imagem', { yPercent: -9 }, { yPercent: 9, ease: 'none', scrollTrigger: { trigger: '.fecho', start: 'top bottom', end: 'bottom top', scrub: true } });
    // O brilho acompanha a rolagem: quem anda com a página passa a navalha pelas letras
    const titulo = achar('#titulo-fecho');
    brilhar(titulo, { ease: 'none', scrollTrigger: { trigger: titulo, start: 'top 80%', end: 'clamp(bottom 25%)', scrub: true } });
  });
}
