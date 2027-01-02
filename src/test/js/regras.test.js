// Roda com o Node: node --test src/test/js. Pelo Maven, quem chama é RegrasDoSiteTest.
import assert from 'node:assert/strict';
import { test } from 'node:test';
import {
  adicionaisDe, combinam, combosDe, DENTE, diasPorExtenso, disponivelCom, economiaDe, etapasDe, expediente, fazOsDois,
  intervaloDoPente, juntar, linhaInteira, ofertaDe, oQueFaz, oQueNaoCombina, paredeDeFotos, podemIrJuntos, resumir, somar, usaODente,
} from '../../main/resources/static/js/regras.js';

const servico = (id, nome, desenho, preco) => ({ id, nome, desenho, preco });
const corte = servico(1, 'Corte', 'CORTE', 30);
const barba = servico(2, 'Barba', 'BARBA', 15);
const corteEBarba = servico(3, 'Corte e barba', 'CORTE_E_BARBA', 40);
const sobrancelha = servico(4, 'Sobrancelha', 'SOBRANCELHA', 5);
const nevou = servico(5, 'Nevou', 'NEVOU', 85);
const luzes = servico(6, 'Luzes', 'LUZES', 80);
const hidratacao = servico(7, 'Hidratação', 'GENERICO', 40);
const TODOS = [corte, barba, corteEBarba, sobrancelha, nevou, luzes, hidratacao];

const barbeiro = (nome, ...servicos) => ({ nome, servicos });
const catalogo = (servicos = TODOS, barbeiros = [barbeiro('Guilherme', ...servicos)]) => ({ servicos, barbeiros });
const trocando = (antigo, preco) => TODOS.map((um) => (um === antigo ? { ...um, preco } : um));
const nomes = (lista) => lista.map(({ nome }) => nome);
const cartoes = (escolhido, opcoes) => combosDe(escolhido, opcoes)
  .map(({ nome, preco, separado, economia }) => [nome, preco, separado, economia]);

const DOIS = ['Corte + Barba', 40, 45, 5];
const COMPLETO = ['Corte + Barba + Sobrancelha', 45, 50, 5];

test('corte e barba não vai com corte nem com barba, em qualquer ordem', () => {
  [corte, barba].forEach((outro) => {
    assert.equal(combinam(corteEBarba, outro), false);
    assert.equal(combinam(outro, corteEBarba), false);
  });
});

test('cada agendamento leva só uma escolha de cabelo', () => {
  const deCabelo = [corte, corteEBarba, nevou, luzes];
  deCabelo.forEach((um) => deCabelo.forEach((outro) => assert.equal(combinam(um, outro), false, `${um.nome} e ${outro.nome}`)));
  assert.equal(combinam(corte, servico(8, 'Corte infantil', 'CORTE', 25)), false);
  [barba, sobrancelha, hidratacao].forEach((outro) => assert.equal(combinam(nevou, outro), true));
  [sobrancelha, hidratacao].forEach((outro) => assert.equal(combinam(corteEBarba, outro), true));
});

test('vale o tipo do desenho, e não o nome', () => {
  assert.equal(combinam({ nome: 'Pacote do noivo', desenho: 'CORTE_E_BARBA' }, { nome: 'Navalhado', desenho: 'CORTE' }), false);
  assert.equal(combinam({ nome: 'Corte e barba', desenho: 'GENERICO' }, corte), true);
});

test('quem escolhe corte vê os dois combos e só a sobrancelha embaixo', () => {
  assert.deepEqual(cartoes(corte, catalogo()), [DOIS, COMPLETO]);
  assert.deepEqual(nomes(adicionaisDe(corte, catalogo())), ['Sobrancelha', 'Hidratação']);
});

test('quem escolhe barba vê os mesmos dois combos e só a sobrancelha embaixo', () => {
  assert.deepEqual(cartoes(barba, catalogo()), [DOIS, COMPLETO]);
  assert.deepEqual(nomes(adicionaisDe(barba, catalogo())), ['Sobrancelha', 'Hidratação']);
});

test('quem escolhe corte e barba vê só a sobrancelha', () => {
  assert.deepEqual(cartoes(corteEBarba, catalogo()), []);
  assert.deepEqual(nomes(adicionaisDe(corteEBarba, catalogo())), ['Sobrancelha', 'Hidratação']);
});

test('quem escolhe nevou ou luzes vê barba e sobrancelha, sem combo', () => {
  [nevou, luzes].forEach((escolhido) => {
    assert.deepEqual(cartoes(escolhido, catalogo()), []);
    assert.deepEqual(nomes(adicionaisDe(escolhido, catalogo())), ['Barba', 'Sobrancelha', 'Hidratação']);
  });
});

test('quem escolhe sobrancelha vê o completo e, embaixo, corte ou barba, um só', () => {
  assert.deepEqual(cartoes(sobrancelha, catalogo()), [COMPLETO]);
  assert.deepEqual(nomes(adicionaisDe(sobrancelha, catalogo())), ['Corte', 'Barba', 'Hidratação']);
  assert.equal(podemIrJuntos(corte, barba, catalogo()), false);
  assert.equal(podemIrJuntos(barba, corte, catalogo()), false);
});

test('um serviço de outro tipo aceita qualquer um, com a mesma regra entre eles', () => {
  assert.deepEqual(cartoes(hidratacao, catalogo()), []);
  assert.deepEqual(nomes(adicionaisDe(hidratacao, catalogo())),
    ['Corte', 'Barba', 'Corte e barba', 'Sobrancelha', 'Nevou', 'Luzes']);
});

test('o combo é o serviço já cadastrado, e o completo é ele mais a sobrancelha', () => {
  [corte, barba].forEach((escolhido) => {
    const [dois, completo] = combosDe(escolhido, catalogo());
    assert.deepEqual([dois.servico, dois.adicionais], [corteEBarba, []]);
    assert.deepEqual([completo.servico, completo.adicionais], [corteEBarba, [sobrancelha]]);
  });
  assert.deepEqual(combosDe(sobrancelha, catalogo())[0].adicionais, [sobrancelha]);
});

test('os preços do combo vêm do cadastro', () => {
  const servicos = trocando(corteEBarba, 38.5);
  assert.deepEqual(cartoes(corte, catalogo(servicos)),
    [['Corte + Barba', 38.5, 45, 6.5], ['Corte + Barba + Sobrancelha', 43.5, 50, 6.5]]);
  assert.equal(somar([{ preco: 0.1 }, { preco: 0.2 }]), 0.3);
});

test('sem economia de verdade não há combo, e a barba volta a ser adicional', () => {
  [45, 45.01, 60].forEach((preco) => {
    const semEconomia = catalogo(trocando(corteEBarba, preco));
    [corte, barba, sobrancelha].forEach((escolhido) => assert.deepEqual(cartoes(escolhido, semEconomia), [], `${preco}`));
    assert.deepEqual(nomes(adicionaisDe(corte, semEconomia)), ['Barba', 'Sobrancelha', 'Hidratação']);
    assert.deepEqual(nomes(adicionaisDe(barba, semEconomia)), ['Corte', 'Sobrancelha', 'Hidratação']);
    assert.equal(podemIrJuntos(corte, barba, semEconomia), true);
  });
  assert.deepEqual(cartoes(corte, catalogo(trocando(corteEBarba, 44.99)))[0], ['Corte + Barba', 44.99, 45, 0.01]);
});

test('um serviço desativado, que não vem na lista, desfaz o combo dele', () => {
  const sem = (...fora) => catalogo(TODOS.filter((um) => !fora.includes(um)));
  assert.deepEqual(cartoes(corte, sem(corteEBarba)), []);
  assert.deepEqual(nomes(adicionaisDe(corte, sem(corteEBarba))), ['Barba', 'Sobrancelha', 'Hidratação']);
  assert.deepEqual(cartoes(corte, sem(barba)), []);
  assert.deepEqual(cartoes(barba, sem(corte)), []);
  assert.deepEqual(cartoes(sobrancelha, sem(barba)), []);
  assert.deepEqual(cartoes(corte, sem(sobrancelha)), [DOIS]);
});

test('só há combo se um barbeiro fizer todos os serviços dele', () => {
  const com = (...barbeiros) => catalogo(TODOS, barbeiros);
  const semCombo = barbeiro('João', corte, barba, sobrancelha);
  const semBarba = barbeiro('Rafael', corte, corteEBarba, sobrancelha);
  const semSobrancelha = barbeiro('Bia', corte, barba, corteEBarba);
  const completo = barbeiro('Guilherme', ...TODOS);

  assert.deepEqual(cartoes(corte, com(semCombo)), []);
  assert.deepEqual(nomes(adicionaisDe(corte, com(semCombo))), ['Barba', 'Sobrancelha']);
  assert.equal(podemIrJuntos(corte, barba, com(semCombo)), true);
  assert.deepEqual(cartoes(corte, com(semBarba)), []);
  assert.deepEqual(cartoes(corte, com(semSobrancelha)), [DOIS]);
  // O que um não faz, o outro não completa: é a mesma pessoa que atende
  assert.deepEqual(cartoes(corte, com(semCombo, semBarba)), []);
  assert.deepEqual(cartoes(corte, com(semCombo, completo)), [DOIS, COMPLETO]);
  assert.deepEqual(nomes(adicionaisDe(corte, com(semCombo, completo))), ['Sobrancelha', 'Hidratação']);
});

// Como a API manda: quem faz corte e faz barba já vem com "Corte e barba" na lista
const ryan = barbeiro('Ryan', barba, corte, { ...corteEBarba, incluido: true });
const soCorte = barbeiro('João', corte);
const soNevou = barbeiro('Bia', nevou);
const fazTodos = barbeiro('Guilherme', ...TODOS);
const EQUIPE = catalogo(TODOS, [fazTodos, ryan, soCorte, soNevou]);

test('quem entra por um barbeiro só vê o que ele faz, também nos combos e adicionais', () => {
  const com = (quem) => disponivelCom(quem, EQUIPE);
  assert.deepEqual(nomes(com(ryan).servicos), ['Corte', 'Barba', 'Corte e barba']);
  [corte, barba].forEach((escolhido) => {
    assert.deepEqual(cartoes(escolhido, com(ryan)), [DOIS], 'sem o completo, porque ele não faz sobrancelha');
    assert.deepEqual(adicionaisDe(escolhido, com(ryan)), []);
  });
  assert.deepEqual(adicionaisDe(corteEBarba, com(ryan)), []);

  [[soCorte, corte], [soNevou, nevou]].forEach(([quem, unico]) => {
    assert.deepEqual(com(quem).servicos, [unico]);
    assert.deepEqual(combosDe(unico, com(quem)), []);
    assert.deepEqual(adicionaisDe(unico, com(quem)), []);
  });

  assert.deepEqual(com(fazTodos).servicos, TODOS);
  assert.deepEqual(cartoes(corte, com(fazTodos)), [DOIS, COMPLETO]);
  assert.equal(disponivelCom(null, EQUIPE), EQUIPE);
});

test('um link que não combina mantém o barbeiro e explica em uma frase', () => {
  assert.deepEqual(oQueNaoCombina(ryan, nevou, [nevou]),
    { servico: null, recado: 'Ryan não faz Nevou, mas você pode escolher um destes serviços.' });
  assert.deepEqual(oQueNaoCombina(ryan, nevou, [nevou, sobrancelha]).recado,
    'Ryan não faz Nevou nem Sobrancelha, mas você pode escolher um destes serviços.');
  assert.deepEqual(oQueNaoCombina(ryan, corte, [corte, sobrancelha]), { servico: corte, recado: 'Ryan não faz Sobrancelha.' });
  assert.deepEqual(oQueNaoCombina(barbeiro('Léo'), corte, [corte]), { servico: null, recado: 'Léo não faz Corte.' });
  assert.equal(oQueNaoCombina(ryan, corteEBarba, [corteEBarba]), null);
  assert.equal(oQueNaoCombina(null, nevou, [nevou]), null);
});

test('diz de forma curta o que cada barbeiro faz', () => {
  assert.equal(oQueFaz(ryan, TODOS), 'Barba e Corte');
  assert.equal(oQueFaz(soCorte, TODOS), 'Corte');
  assert.equal(oQueFaz(soNevou, TODOS), 'Nevou');
  assert.equal(oQueFaz(fazTodos, TODOS), 'Todos os serviços');
  assert.equal(oQueFaz(barbeiro('Rafael', corteEBarba, sobrancelha), TODOS), 'Corte e barba e Sobrancelha');
  assert.equal(oQueFaz(barbeiro('Léo'), TODOS), '');
});

test('faz o combo quem faz corte e faz barba, pelo tipo', () => {
  assert.equal(fazOsDois([corte, barba]), true);
  assert.equal(fazOsDois([servico(8, 'Navalhado', 'CORTE', 20), servico(9, 'Toalha quente', 'BARBA', 20)]), true);
  [[corte], [barba], [corte, nevou], [corteEBarba], []].forEach((lista) => assert.equal(fazOsDois(lista), false));
});

test('com vários no cadastro, vale o combo mais barato e a menor economia', () => {
  const outros = [servico(8, 'Barba na toalha', 'BARBA', 25), servico(9, 'Pacote do noivo', 'CORTE_E_BARBA', 90)];
  assert.deepEqual(cartoes(corte, catalogo([...TODOS, ...outros])), [DOIS, COMPLETO]);
  // Com o corte infantil, o separado sai mais barato do que o combo: só esse par continua valendo
  const infantil = servico(10, 'Corte infantil', 'CORTE', 20);
  const comInfantil = catalogo([...TODOS, infantil]);
  assert.deepEqual(cartoes(infantil, comInfantil), []);
  assert.equal(podemIrJuntos(infantil, barba, comInfantil), true);
  assert.equal(podemIrJuntos(corte, barba, comInfantil), false);
  assert.deepEqual(nomes(adicionaisDe(barba, comInfantil)), ['Sobrancelha', 'Hidratação', 'Corte infantil']);
});

test('quem escolhe o combo direto na lista vê a mesma economia', () => {
  assert.equal(economiaDe(corteEBarba, catalogo()), 5);
  assert.equal(economiaDe(corte, catalogo()), 0);
  assert.equal(economiaDe(corteEBarba, catalogo(TODOS.filter((um) => um !== barba))), 0);
});

test('o cartão do combo anuncia a economia só quando ela existe', () => {
  const oferta = { economia: 5, separado: 45 };
  assert.deepEqual(ofertaDe(corteEBarba, catalogo()), oferta);
  [corte, barba, sobrancelha, nevou].forEach((um) => assert.equal(ofertaDe(um, catalogo()), null));
  // Com o Ryan, que faz os três, vale a mesma oferta. Sem ninguém que faça, não.
  const ryan = barbeiro('Ryan', corte, barba, corteEBarba);
  assert.deepEqual(ofertaDe(corteEBarba, disponivelCom(ryan, catalogo(TODOS, [ryan]))), oferta);
  assert.equal(ofertaDe(corteEBarba, catalogo(TODOS, [])), null);
  assert.equal(ofertaDe(corteEBarba, catalogo(TODOS, [barbeiro('Lia', corte), barbeiro('Caio', barba)])), null);
  // Combo pelo mesmo preço dos dois não é promoção. Os centavos não se perdem na conta.
  const semDesconto = servico(3, 'Corte e barba', 'CORTE_E_BARBA', 45);
  assert.equal(ofertaDe(semDesconto, catalogo([corte, barba, semDesconto])), null);
  const quebrado = servico(3, 'Corte e barba', 'CORTE_E_BARBA', 39.9);
  assert.deepEqual(ofertaDe(quebrado, catalogo([corte, barba, quebrado])), { economia: 5.1, separado: 45 });
});

test('sem nada para acrescentar, as listas ficam vazias', () => {
  const poucos = catalogo([corte, corteEBarba, nevou]);
  [corte, corteEBarba, nevou].forEach((escolhido) => {
    assert.deepEqual(combosDe(escolhido, poucos), []);
    assert.deepEqual(adicionaisDe(escolhido, poucos), []);
  });
  const separados = catalogo([corte, hidratacao], [barbeiro('João', corte), barbeiro('Bia', hidratacao)]);
  assert.deepEqual(adicionaisDe(corte, separados), []);
});

test('conta só as etapas que a pessoa vai ver', () => {
  assert.deepEqual(etapasDe({ temAdicionais: true, temBarbeiros: false }), ['servico', 'adicionais', 'data', 'horario', 'contato']);
  assert.equal(etapasDe({ temAdicionais: true, temBarbeiros: true }).length, 6);
  assert.equal(etapasDe({ temAdicionais: false, temBarbeiros: false }).length, 4);
});

test('resume os serviços do bilhete', () => {
  assert.equal(resumir([corte]), 'Corte');
  assert.equal(resumir([corte, sobrancelha]), 'Corte e sobrancelha');
  assert.equal(resumir([corteEBarba]), 'Corte e barba');
  assert.equal(resumir([corteEBarba, sobrancelha]), 'Corte, barba e sobrancelha');
  assert.equal(resumir([nevou, barba, sobrancelha]), 'Nevou, barba e sobrancelha');
  assert.equal(resumir([corte, servico(8, 'SPA dos pés', 'GENERICO', 50)]), 'Corte e SPA dos pés');
});

test('junta os nomes', () => {
  assert.equal(juntar(['Corte']), 'Corte');
  assert.equal(juntar(['Corte', 'Barba', 'Luzes']), 'Corte, Barba e Luzes');
});

test('escreve os dias da semana', () => {
  const semana = ['SEGUNDA', 'TERCA', 'QUARTA', 'QUINTA', 'SEXTA', 'SABADO', 'DOMINGO'];
  assert.equal(diasPorExtenso(semana), 'todos os dias');
  assert.equal(diasPorExtenso(semana.slice(0, 6)), 'segunda a sábado');
  assert.equal(diasPorExtenso(semana.slice(5)), 'sábado e domingo');
  assert.equal(diasPorExtenso(['TERCA', 'QUINTA', 'SABADO']), 'terça, quinta e sábado');
  assert.equal(diasPorExtenso(['SEGUNDA', 'TERCA', 'QUARTA', 'SEXTA']), 'segunda a quarta e sexta');
  assert.equal(diasPorExtenso(['DOMINGO']), 'domingo');
});

test('escreve o expediente', () => {
  assert.equal(expediente({ dias: ['SABADO', 'DOMINGO'], inicioExpediente: '09:00', fimExpediente: '13:00' }),
    'Sábado e domingo, das 09:00 às 13:00');
});

test('a parede de fotos não deixa buraco nem sobrepõe, com qualquer quantidade de serviços', () => {
  [2, 3, 4].forEach((colunas) => {
    for (let quantas = 1; quantas <= 30; quantas++) {
      const nome = `${quantas} fotos em ${colunas} colunas`;
      const lugares = paredeDeFotos(quantas, colunas).map((area) => area.split(' / ').map(Number));
      assert.equal(lugares.length, quantas, nome);
      const fins = [];
      for (let coluna = 1; coluna <= colunas; coluna++) {
        // A primeira coluna começa embaixo do título
        let linha = coluna === 1 ? 14 : 1;
        lugares.filter(([, de]) => de === coluna).forEach(([de, , ate]) => {
          assert.equal(de, linha, nome);
          assert.ok(ate - de >= 14, `${nome}: ${ate - de} linhas`);
          linha = ate;
        });
        if (linha > 14) fins.push(linha);
      }
      assert.equal(new Set(fins).size, 1, `${nome}: ${fins}`);
    }
  });
});

test('no celular, a parede não deixa vazio ao lado de nenhuma foto', () => {
  for (let quantas = 1; quantas <= 30; quantas++) {
    let meia = 0;
    for (let i = 0; i < quantas; i++) {
      if (linhaInteira(i, quantas)) assert.equal(meia % 2, 0, `${quantas} fotos: vazio antes da ${i + 1}ª`);
      else meia++;
    }
    assert.equal(meia % 2, 0, `${quantas} fotos: vazio no fim`);
  }
});

test('cada dente do pente vale meia hora', () => {
  assert.equal(DENTE, 30);
  const dentes = (inicio, fim) => [540, 570, 600, 630].filter((minuto) => usaODente(minuto, inicio, fim));
  assert.deepEqual(dentes(540, 570), [540]); // 09:00 às 09:30
  assert.deepEqual(dentes(540, 550), [540]); // um serviço rápido também aparece
  assert.deepEqual(dentes(540, 590), [540, 570]); // 09:00 às 09:50
  assert.deepEqual(dentes(555, 585), [540, 570]); // 09:15 às 09:45, marcado antes da regra
  assert.deepEqual(dentes(570, 630), [570, 600]);
});

test('as horas do pente ficam a intervalos iguais e cabem no celular', () => {
  assert.equal(intervaloDoPente(9), 3); // 9h, 12h, 15h, 18h
  assert.equal(intervaloDoPente(10), 2); // 9h, 11h, 13h, 15h, 17h, 19h
  assert.equal(intervaloDoPente(12), 3); // 8h, 11h, 14h, 17h, 20h
  assert.equal(intervaloDoPente(4), 1);
  assert.equal(intervaloDoPente(24), 6);
  for (let horas = 1; horas <= 24; horas++) {
    assert.ok(Math.floor(horas / intervaloDoPente(horas)) + 1 <= 6, `${horas} horas`);
  }
});
