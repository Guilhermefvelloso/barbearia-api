package br.com.barbearia.barbeiro;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalTime;

import br.com.barbearia.comum.RegraNegocioException;
import org.junit.jupiter.api.Test;

class BarbeiroTest {

    private static final LocalTime NOVE = LocalTime.of(9, 0);
    private static final LocalTime DEZOITO = LocalTime.of(18, 0);

    @Test
    void comecaAtivo() {
        assertThat(new Barbeiro("Carlos", NOVE, DEZOITO).isAtivo()).isTrue();
    }

    @Test
    void recusaFimAntesDoInicio() {
        assertThatThrownBy(() -> new Barbeiro("Carlos", DEZOITO, NOVE))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void recusaInicioIgualAoFim() {
        assertThatThrownBy(() -> new Barbeiro("Carlos", NOVE, NOVE))
                .isInstanceOf(RegraNegocioException.class);
    }
}
