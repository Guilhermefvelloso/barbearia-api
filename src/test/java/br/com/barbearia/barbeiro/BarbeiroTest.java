package br.com.barbearia.barbeiro;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Set;

import br.com.barbearia.comum.RegraNegocioException;
import br.com.barbearia.servico.Desenho;
import br.com.barbearia.servico.Servico;
import org.junit.jupiter.api.Test;

class BarbeiroTest {

    private static final LocalTime NOVE = LocalTime.of(9, 0);
    private static final LocalTime DEZOITO = LocalTime.of(18, 0);

    private final Servico corte = new Servico("Corte", 30, new BigDecimal("45.00"), Desenho.CORTE);
    private final Servico barba = new Servico("Barba", 20, new BigDecimal("30.00"), Desenho.BARBA);
    private final Servico luzes = new Servico("Luzes", 90, new BigDecimal("150.00"), Desenho.LUZES);

    @Test
    void comecaAtivo() {
        assertThat(new Barbeiro("Carlos", NOVE, DEZOITO, Set.of(corte)).isAtivo()).isTrue();
    }

    @Test
    void recusaFimAntesDoInicio() {
        assertThatThrownBy(() -> new Barbeiro("Carlos", DEZOITO, NOVE, Set.of(corte)))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void recusaInicioIgualAoFim() {
        assertThatThrownBy(() -> new Barbeiro("Carlos", NOVE, NOVE, Set.of(corte)))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void fazSoOsServicosEscolhidos() {
        Barbeiro carlos = new Barbeiro("Carlos", NOVE, DEZOITO, Set.of(corte, barba));

        assertThat(carlos.faz(corte)).isTrue();
        assertThat(carlos.faz(luzes)).isFalse();
    }

    @Test
    void trocaOsServicosAoEditar() {
        Barbeiro carlos = new Barbeiro("Carlos", NOVE, DEZOITO, Set.of(corte, barba));

        carlos.atualizar("Carlos", NOVE, DEZOITO, Set.of(corte, luzes));

        assertThat(carlos.getServicos()).containsExactlyInAnyOrder(corte, luzes);
    }

    /** Quem edita não vê os desativados, então não escolheu tirar nenhum deles. */
    @Test
    void mantemOServicoDesativadoAoEditarParaEleVoltarSeForReativado() {
        Barbeiro carlos = new Barbeiro("Carlos", NOVE, DEZOITO, Set.of(corte, luzes));
        luzes.desativar();

        carlos.atualizar("Carlos", NOVE, DEZOITO, Set.of(barba));

        assertThat(carlos.getServicos()).containsExactlyInAnyOrder(barba, luzes);
    }

    @Test
    void voltaAFicarAtivo() {
        Barbeiro carlos = new Barbeiro("Carlos", NOVE, DEZOITO, Set.of(corte));
        carlos.desativar();

        carlos.reativar();

        assertThat(carlos.isAtivo()).isTrue();
    }
}
