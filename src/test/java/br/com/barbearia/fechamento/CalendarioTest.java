package br.com.barbearia.fechamento;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import br.com.barbearia.barbeiro.Barbeiro;
import br.com.barbearia.barbeiro.DiaDaSemana;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class CalendarioTest {

    private static final LocalDate SEXTA = LocalDate.of(2027, 1, 15);

    private final Barbeiro carlos = barbeiro(1L);
    private final Barbeiro pedro = barbeiro(2L);

    @Test
    void semDatasFechadasValeSoASemana() {
        Calendario calendario = new Calendario(List.of());

        assertThat(calendario.atende(carlos, SEXTA)).isTrue();
        assertThat(calendario.atende(carlos, SEXTA.plusDays(2))).as("domingo").isFalse();
    }

    @Test
    void aDataDaBarbeariaValeParaTodos() {
        Calendario calendario = new Calendario(List.of(new DataFechada(SEXTA, null, "Feriado")));

        assertThat(calendario.atende(carlos, SEXTA)).isFalse();
        assertThat(calendario.atende(pedro, SEXTA)).isFalse();
        assertThat(calendario.atende(pedro, SEXTA.plusDays(1))).isTrue();
    }

    @Test
    void aFolgaValeSoParaOBarbeiroDela() {
        Calendario calendario = new Calendario(List.of(new DataFechada(SEXTA, pedro, null)));

        assertThat(calendario.atende(carlos, SEXTA)).isTrue();
        assertThat(calendario.atende(pedro, SEXTA)).isFalse();
    }

    /** De segunda a sábado. */
    private static Barbeiro barbeiro(long id) {
        Barbeiro barbeiro = new Barbeiro("Barbeiro " + id, LocalTime.of(9, 0), LocalTime.of(18, 0),
                EnumSet.range(DiaDaSemana.SEGUNDA, DiaDaSemana.SABADO), Set.of());
        ReflectionTestUtils.setField(barbeiro, "id", id);
        return barbeiro;
    }
}
