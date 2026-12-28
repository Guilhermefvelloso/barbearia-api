// Roda com o Node: node --test src/test/js. Pelo Maven, quem chama é RegrasDoSiteTest.
import assert from 'node:assert/strict';
import { test } from 'node:test';
import {
  combinam, DENTE, diasPorExtenso, expediente, intervaloDoPente, juntar, linhaInteira, paredeDeFotos, porQueSairam, usaODente,
} from '../../main/resources/static/js/regras.js';

const servico = (nome, desenho) => ({ nome, desenho });
const corte = servico('Corte', 'CORTE');
const barba = servico('Barba', 'BARBA');
const completo = servico('Corte e barba', 'CORTE_E_BARBA');
const luzes = servico('Luzes', 'LUZES');

test('corte e barba não vai com corte nem com barba, em qualquer ordem', () => {
  [corte, barba].forEach((outro) => {
    assert.equal(combinam(completo, outro), false);
    assert.equal(combinam(outro, completo), false);
  });
});

test('os outros serviços vão juntos', () => {
  assert.equal(combinam(corte, barba), true);
  assert.equal(combinam(completo, luzes), true);
  assert.equal(combinam(corte, servico('Corte infantil', 'CORTE')), true);
});

test('vale o tipo do desenho, e não o nome', () => {
  assert.equal(combinam(servico('Pacote do noivo', 'CORTE_E_BARBA'), servico('Navalhado', 'CORTE')), false);
  assert.equal(combinam(servico('Corte e barba', 'GENERICO'), corte), true);
});

test('explica quem ficou de fora', () => {
  assert.equal(porQueSairam([completo], [corte, barba]), 'Corte e Barba ficaram de fora porque já estão em Corte e barba.');
  assert.equal(porQueSairam([completo], [corte]), 'Corte ficou de fora porque já está em Corte e barba.');
  assert.equal(porQueSairam([corte], [completo]), 'Corte e barba ficou de fora porque já inclui Corte.');
  assert.equal(porQueSairam([luzes, corte, barba], [completo]), 'Corte e barba ficou de fora porque já inclui Corte e Barba.');
  assert.equal(porQueSairam([luzes], []), '');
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
