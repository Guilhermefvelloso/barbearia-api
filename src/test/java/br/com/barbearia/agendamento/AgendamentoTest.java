package br.com.barbearia.agendamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;

import br.com.barbearia.barbeiro.Barbeiro;
import br.com.barbearia.cliente.Cliente;
import br.com.barbearia.comum.ConflitoException;
import br.com.barbearia.servico.Servico;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AgendamentoTest {

    private static final String DIA = "2027-01-15T";

    private final Servico corte = new Servico("Corte", 30, new BigDecimal("45.00"));
    private final Agendamento das14As1430 = agendar("14:00");

    @Test
    void calculaOFimPelaDuracaoDoServico() {
        assertThat(das14As1430.getFim()).isEqualTo(DIA + "14:30");
    }

    @Test
    void mantemOFimEOPrecoQuandoOServicoMuda() {
        corte.atualizar("Corte", 60, new BigDecimal("80.00"));

        assertThat(das14As1430.getFim()).isEqualTo(DIA + "14:30");
        assertThat(das14As1430.getPreco()).isEqualByComparingTo("45.00");
    }

    @ParameterizedTest(name = "{0}: {1} às {2}")
    @CsvSource({
            "no começo,      13:45, 14:15",
            "no meio,        14:10, 14:20",
            "no fim,         14:15, 14:45",
            "mesmo horário,  14:00, 14:30",
            "em volta,       13:30, 15:00"})
    void percebeASobreposicao(String caso, String inicio, String fim) {
        assertThat(das14As1430.sobrepoe(LocalDateTime.parse(DIA + inicio), LocalDateTime.parse(DIA + fim))).isTrue();
    }

    @ParameterizedTest(name = "{0}: {1} às {2}")
    @CsvSource({
            "encostado antes,  13:30, 14:00",
            "encostado depois, 14:30, 15:00"})
    void permiteHorariosEncostados(String caso, String inicio, String fim) {
        assertThat(das14As1430.sobrepoe(LocalDateTime.parse(DIA + inicio), LocalDateTime.parse(DIA + fim))).isFalse();
    }

    @Test
    void cancelaUmaVezSo() {
        das14As1430.cancelar();

        assertThat(das14As1430.getStatus()).isEqualTo(StatusAgendamento.CANCELADO);
        assertThatThrownBy(das14As1430::cancelar).isInstanceOf(ConflitoException.class);
    }

    private Agendamento agendar(String hora) {
        return new Agendamento(new Cliente("João", "21999991234"),
                new Barbeiro("Carlos", LocalTime.of(9, 0), LocalTime.of(18, 0)), corte, LocalDateTime.parse(DIA + hora));
    }
}
