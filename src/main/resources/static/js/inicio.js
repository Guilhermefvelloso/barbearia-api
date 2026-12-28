import { api } from './api.js';
import { foto } from './desenhos.js';
import { aoVoltar, carregar, criar, duracao, emMinutos, emTrechos, linkDaArea, listaVazia, mostrarConteudo, pente, preco } from './interface.js';
import { brilhar, comMovimento, gsap, ScrollTrigger } from './movimento.js';
import { expediente, linhaInteira, paredeDeFotos } from './regras.js';

const raiz = document.documentElement;
const achar = (seletor) => document.querySelector(seletor);

// O GSAP desfaz tudo sozinho se a pessoa ligar "reduzir movimento" com a página aberta
const movimento = gsap?.matchMedia();
const animar = (preparar) => movimento?.add('(prefers-reduced-motion: no-preference)', preparar);

// O que cada seção mostra agora
const mostrados = new Map();

prepararTopo();
prepararFilme();
prepararAbertura();
mostrarServicos();
mostrarBarbeiros();
prepararFecho();

aoVoltar(() => {
  conferir(api.servicos, mostrarServicos);
  conferir(api.barbeiros, mostrarBarbeiros);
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

// ---------- Vídeo ----------

/** Roda sozinho, mas para fora da tela. Com "reduzir movimento" ou internet lenta, fica só a capa. */
function prepararFilme() {
  const filme = achar('.abertura-filme');
  const video = filme.querySelector('video');
  const controle = achar('.filme-controle');
  const internet = navigator.connection;
  let rodar = comMovimento() && !internet?.saveData && !['slow-2g', '2g', '3g'].includes(internet?.effectiveType);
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

/** O texto já está pronto por trás da cortina. Quando ela se abre, só o filme se acomoda e um brilho passa pelo título. */
function prepararAbertura() {
  if (!gsap) raiz.classList.remove('com-cortina');
  animar(() => {
    const titulo = achar('#titulo');
    if (raiz.classList.contains('com-cortina')) {
      const [cima, baixo] = document.querySelectorAll('.cortina i');
      gsap.timeline()
        .to('.cortina b', { scaleX: 1, duration: 0.45, ease: 'expo.inOut' })
        .to(cima, { yPercent: -101, duration: 0.85, ease: 'expo.inOut' })
        .to(baixo, { yPercent: 101, duration: 0.85, ease: 'expo.inOut' }, '<')
        .to('.cortina b', { autoAlpha: 0, duration: 0.35 }, '<0.3')
        .fromTo('.abertura-filme', { scale: 1.16 }, { scale: 1, duration: 2.2, ease: 'power3.out' }, '<')
        .add(brilhar(titulo, { duration: 1.5 }), '<0.1')
        .add(() => raiz.classList.remove('com-cortina'), 1.35);
    } else {
      brilhar(titulo, { duration: 1.5 });
    }

    // Ao rolar, o vídeo desce mais devagar que a página
    gsap.timeline({ defaults: { ease: 'none' }, scrollTrigger: { trigger: '.abertura', start: 'top top', end: 'bottom top', scrub: true } })
      .to('.abertura-filme', { yPercent: 16 }, 0)
      .to('.abertura-texto', { yPercent: -14 }, 0);

    return () => raiz.classList.remove('com-cortina');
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
    buscar: api.servicos,
    mostrar(servicos) {
      mostrados.set(mostrarServicos, JSON.stringify(servicos));
      achar('[data-convite]').hidden = !servicos.length;
      if (!servicos.length) {
        mostrarVazia(alvo, listaVazia('tesoura', 'Nenhum serviço cadastrado ainda.', linkDaArea('Cadastrar serviço', '/cadastros.html')));
        return;
      }
      mostrarConteudo(alvo, parede(servicos));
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
    const inteira = linhaInteira(i, quantos);
    // Quanto da tela a foto ocupa. Lado a lado, pede um pouco menos, porque o arquivo menor já basta no celular.
    const largura = `(max-width: 44rem) ${inteira ? 92 : 40}vw, (max-width: 60rem) 45vw, (max-width: 80rem) calc(100vw / ${media}), calc(100vw / ${larga})`;
    return criar('li', {
      class: inteira && 'linha-inteira',
      style: `--em-2: ${em2[i]}; --em-media: ${emMedia[i]}; --em-larga: ${emLarga[i]}`,
    }, placa(servico, largura));
  }));
}

function placa(servico, largura) {
  // A letra cresce até a maior palavra ocupar a largura da placa
  const letras = Math.max(...servico.nome.split(/\s+/).map((palavra) => palavra.length));
  return criar('a', { class: 'placa noite', 'data-mexe': true, href: `/agendar.html?servico=${servico.id}` },
    foto(servico.desenho, largura),
    criar('div', { class: 'placa-texto' },
      criar('h3', { class: 'letreiro', style: `--letras: ${letras}` }, servico.nome),
      criar('p', { class: 'placa-dados' },
        criar('span', { class: 'placa-preco' }, preco(servico.preco)), ' ',
        criar('span', {}, duracao(servico.duracaoMinutos)), ' ',
        criar('span', { class: 'placa-agendar' }, 'Agendar'))));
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
  carregar(alvo, {
    texto: 'Carregando os barbeiros…',
    falha: 'Não deu para mostrar os barbeiros.',
    buscar: api.barbeiros,
    mostrar(barbeiros) {
      mostrados.set(mostrarBarbeiros, JSON.stringify(barbeiros));
      // Sem barbeiros não há pente para explicar
      achar('[data-legenda]').hidden = !barbeiros.length;
      if (!barbeiros.length) {
        mostrarVazia(alvo, listaVazia('jaleco', 'Nenhum barbeiro cadastrado ainda.', linkDaArea('Cadastrar barbeiro', '/cadastros.html')));
        return;
      }
      // Todos no mesmo eixo de horas, para dar para comparar
      const inicio = Math.min(...barbeiros.map((barbeiro) => emMinutos(barbeiro.inicioExpediente)));
      const fim = Math.max(...barbeiros.map((barbeiro) => emMinutos(barbeiro.fimExpediente)));
      mostrarConteudo(alvo, criar('ul', {}, barbeiros.map((barbeiro) => linhaDoBarbeiro(barbeiro, inicio, fim))));
      animarPentes(alvo.querySelectorAll('.barbeiro'));
    },
  });
}

function linhaDoBarbeiro(barbeiro, inicio, fim) {
  const quando = expediente(barbeiro);
  const entra = emMinutos(barbeiro.inicioExpediente);
  const sai = emMinutos(barbeiro.fimExpediente);
  return criar('li', { class: 'barbeiro' },
    criar('div', {}, criar('h3', {}, barbeiro.nome), criar('p', {}, emTrechos(quando))),
    pente({ inicio, fim, ativo: (minuto) => minuto >= entra && minuto <= sai, descricao: `Expediente: ${quando}` }),
    criar('a', { class: 'botao botao-contorno', href: `/agendar.html?barbeiro=${barbeiro.id}`, 'aria-label': `Agendar com ${barbeiro.nome}` }, 'Agendar'));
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
