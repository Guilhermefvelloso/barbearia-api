package br.com.barbearia.barbeiro;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;

import br.com.barbearia.comum.RegraNegocioException;
import br.com.barbearia.servico.Desenho;
import br.com.barbearia.servico.Servico;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BarbeiroTest {

    private static final LocalTime NOVE = LocalTime.of(9, 0);
    private static final LocalTime DEZOITO = LocalTime.of(18, 0);
    private static final Set<DiaDaSemana> SEGUNDA_A_SABADO =
            EnumSet.range(DiaDaSemana.SEGUNDA, DiaDaSemana.SABADO);

    private final Servico corte = new Servico("Corte", 30, new BigDecimal("45.00"), Desenho.CORTE);
    private final Servico barba = new Servico("Barba", 20, new BigDecimal("30.00"), Desenho.BARBA);
    private final Servico combo = new Servico("Combo", 40, new BigDecimal("70.00"), Desenho.CORTE_E_BARBA);
    private final Servico luzes = new Servico("Luzes", 90, new BigDecimal("150.00"), Desenho.LUZES);

    @Test
    void comecaAtivo() {
        assertThat(new Barbeiro("Carlos", NOVE, DEZOITO, SEGUNDA_A_SABADO, Set.of(corte)).isAtivo()).isTrue();
    }

    @Test
    void recusaFimAntesDoInicio() {
        assertThatThrownBy(() -> new Barbeiro("Carlos", DEZOITO, NOVE, SEGUNDA_A_SABADO, Set.of(corte)))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void recusaInicioIgualAoFim() {
        assertThatThrownBy(() -> new Barbeiro("Carlos", NOVE, NOVE, SEGUNDA_A_SABADO, Set.of(corte)))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void fazSoOsServicosEscolhidos() {
        Barbeiro carlos = new Barbeiro("Carlos", NOVE, DEZOITO, SEGUNDA_A_SABADO, Set.of(corte, barba));

        assertThat(carlos.faz(corte)).isTrue();
        assertThat(carlos.faz(luzes)).isFalse();
    }

    /** Vale o tipo do serviço, e não o nome. */
    @Test
    void quemFazCorteEBarbaTambemFazOsDoisJuntos() {
        Barbeiro carlos = new Barbeiro("Carlos", NOVE, DEZOITO, SEGUNDA_A_SABADO, Set.of(corte, barba));

        assertThat(carlos.faz(combo)).isTrue();
        assertThat(carlos.inclui(combo)).isTrue();
        assertThat(carlos.getServicos()).as("o cadastro não muda").containsExactlyInAnyOrder(corte, barba);

        combo.atualizar("Corte e barba", 40, new BigDecimal("70.00"), Desenho.GENERICO);
        assertThat(carlos.faz(combo)).isFalse();
    }

    @Test
    void quemFazSoUmDosDoisNaoFazOCombo() {
        for (Servico sozinho : Set.of(corte, barba, luzes)) {
            assertThat(new Barbeiro("Carlos", NOVE, DEZOITO, SEGUNDA_A_SABADO, Set.of(sozinho)).faz(combo)).isFalse();
        }
    }

    @Test
    void oComboSoVemIncluidoComOsTresAtivos() {
        Barbeiro carlos = new Barbeiro("Carlos", NOVE, DEZOITO, SEGUNDA_A_SABADO, Set.of(corte, barba));

        for (Servico um : Set.of(corte, barba, combo)) {
            um.desativar();
            assertThat(carlos.faz(combo)).as("com %s desativado", um.getNome()).isFalse();
            um.reativar();
        }
        assertThat(carlos.faz(combo)).isTrue();
    }

    @Test
    void oQueEstaMarcadoNoCadastroNaoContaComoIncluido() {
        Barbeiro carlos = new Barbeiro("Carlos", NOVE, DEZOITO, SEGUNDA_A_SABADO, Set.of(corte, barba, combo));

        assertThat(carlos.faz(combo)).isTrue();
        assertThat(carlos.inclui(combo)).isFalse();
    }

    /** De segunda, 11/01/2027, a domingo. */
    @ParameterizedTest
    @CsvSource({"2027-01-11, SEGUNDA", "2027-01-12, TERCA", "2027-01-13, QUARTA", "2027-01-14, QUINTA",
            "2027-01-15, SEXTA", "2027-01-16, SABADO", "2027-01-17, DOMINGO"})
    void trabalhaSoNosDiasEscolhidos(LocalDate data, DiaDaSemana dia) {
        Barbeiro soNesseDia = new Barbeiro("Carlos", NOVE, DEZOITO, Set.of(dia), Set.of(corte));

        assertThat(data.minusDays(7).datesUntil(data.plusDays(7)).filter(soNesseDia::trabalhaEm))
                .containsExactly(data.minusDays(7), data);
    }

    @Test
    void trocaOsDiasAoEditarEMostraNaOrdemDaSemana() {
        Barbeiro carlos = new Barbeiro("Carlos", NOVE, DEZOITO, SEGUNDA_A_SABADO, Set.of(corte));

        carlos.atualizar("Carlos", NOVE, DEZOITO,
                Set.of(DiaDaSemana.DOMINGO, DiaDaSemana.SEXTA, DiaDaSemana.TERCA), Set.of(corte));

        assertThat(carlos.getDias()).containsExactly(DiaDaSemana.TERCA, DiaDaSemana.SEXTA, DiaDaSemana.DOMINGO);
    }

    @Test
    void trocaOsServicosAoEditar() {
        Barbeiro carlos = new Barbeiro("Carlos", NOVE, DEZOITO, SEGUNDA_A_SABADO, Set.of(corte, barba));

        carlos.atualizar("Carlos", NOVE, DEZOITO, SEGUNDA_A_SABADO, Set.of(corte, luzes));

        assertThat(carlos.getServicos()).containsExactlyInAnyOrder(corte, luzes);
    }

    /** Quem edita não vê os desativados, então não escolheu tirar nenhum deles. */
    @Test
    void mantemOServicoDesativadoAoEditarParaEleVoltarSeForReativado() {
        Barbeiro carlos = new Barbeiro("Carlos", NOVE, DEZOITO, SEGUNDA_A_SABADO, Set.of(corte, luzes));
        luzes.desativar();

        carlos.atualizar("Carlos", NOVE, DEZOITO, SEGUNDA_A_SABADO, Set.of(barba));

        assertThat(carlos.getServicos()).containsExactlyInAnyOrder(barba, luzes);
    }

    @Test
    void voltaAFicarAtivo() {
        Barbeiro carlos = new Barbeiro("Carlos", NOVE, DEZOITO, SEGUNDA_A_SABADO, Set.of(corte));
        carlos.desativar();

        carlos.reativar();

        assertThat(carlos.isAtivo()).isTrue();
    }
}
