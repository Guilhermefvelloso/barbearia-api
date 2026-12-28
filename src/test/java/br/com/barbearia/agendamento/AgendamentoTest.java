package br.com.barbearia.agendamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import br.com.barbearia.barbeiro.Barbeiro;
import br.com.barbearia.barbeiro.DiaDaSemana;
import br.com.barbearia.cliente.Cliente;
import br.com.barbearia.comum.ConflitoException;
import br.com.barbearia.servico.Desenho;
import br.com.barbearia.servico.Servico;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AgendamentoTest {

    private static final String DIA = "2027-01-15T";

    private final Servico corte = new Servico("Corte", 30, new BigDecimal("45.00"), Desenho.CORTE);
    private final Servico barba = new Servico("Barba", 20, new BigDecimal("30.00"), Desenho.BARBA);
    private final Servico oleo = new Servico("Óleo", 5, new BigDecimal("9.90"), Desenho.GENERICO);
    private final Servico sobrancelha = new Servico("Sobrancelha", 10, new BigDecimal("15.00"), Desenho.SOBRANCELHA);
    private final Agendamento das14As1430 = agendar("14:00");

    @Test
    void calculaOFimPelaDuracaoDoServico() {
        assertThat(das14As1430.getFim()).isEqualTo(DIA + "14:30");
    }

    @Test
    void somaADuracaoEOPrecoDosAdicionais() {
        Agendamento comAdicionais = agendar("14:00", corte, sobrancelha, barba);

        assertThat(comAdicionais.getFim()).isEqualTo(DIA + "15:00");
        assertThat(comAdicionais.getPreco()).isEqualByComparingTo("90.00");
        assertThat(comAdicionais.sobrepoe(LocalDateTime.parse(DIA + "14:55"), LocalDateTime.parse(DIA + "15:25")))
                .isTrue();
    }

    @Test
    void mostraOPrincipalPrimeiroEOsAdicionaisEmOrdemAlfabetica() {
        Agendamento comAdicionais = agendar("14:00", corte, sobrancelha, oleo, barba);

        assertThat(das14As1430.getAdicionais()).isEmpty();
        assertThat(comAdicionais.getServico()).isEqualTo(corte);
        assertThat(comAdicionais.getAdicionais()).containsExactly(barba, oleo, sobrancelha);
    }

    @Test
    void chamaPeloNomeDigitadoEQuemNaoTemPeloDoCadastro() {
        assertThat(das14As1430.getNomeParaContato()).isEqualTo("João");
        assertThat(agendar("Joãozinho", "14:00", corte).getNomeParaContato()).isEqualTo("Joãozinho");
    }

    @Test
    void mantemOFimEOPrecoQuandoOsServicosMudam() {
        Agendamento comAdicional = agendar("14:00", corte, barba);

        corte.atualizar("Corte", 60, new BigDecimal("80.00"), Desenho.CORTE);
        barba.atualizar("Barba", 60, new BigDecimal("80.00"), Desenho.BARBA);

        assertThat(comAdicional.getFim()).isEqualTo(DIA + "14:50");
        assertThat(comAdicional.getPreco()).isEqualByComparingTo("75.00");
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
        return agendar(hora, corte);
    }

    private Agendamento agendar(String hora, Servico... servicos) {
        return agendar(null, hora, servicos);
    }

    private Agendamento agendar(String nomeDigitado, String hora, Servico... servicos) {
        return new Agendamento(new Cliente("João", "21999991234"), nomeDigitado,
                new Barbeiro("Carlos", LocalTime.of(9, 0), LocalTime.of(18, 0), EnumSet.allOf(DiaDaSemana.class),
                        Set.of(servicos)),
                List.of(servicos), LocalDateTime.parse(DIA + hora), "ABCDE-FGHJK");
    }
}
