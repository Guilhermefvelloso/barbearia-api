package br.com.barbearia.agendamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import br.com.barbearia.barbeiro.Barbeiro;
import br.com.barbearia.barbeiro.BarbeiroService;
import br.com.barbearia.cliente.Cliente;
import br.com.barbearia.cliente.ClienteService;
import br.com.barbearia.comum.RegraNegocioException;
import br.com.barbearia.servico.Servico;
import br.com.barbearia.servico.ServicoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** O relógio está parado em 14/01/2027, às 10:05 em São Paulo (13:05 em UTC). */
class AgendamentoServiceTest {

    private static final LocalDate HOJE = LocalDate.of(2027, 1, 14);
    private static final Clock RELOGIO =
            Clock.fixed(Instant.parse("2027-01-14T13:05:00Z"), ZoneId.of("America/Sao_Paulo"));

    private final AgendamentoRepository repository = mock(AgendamentoRepository.class);
    private final ClienteService clienteService = mock(ClienteService.class);
    private final BarbeiroService barbeiroService = mock(BarbeiroService.class);
    private final ServicoService servicoService = mock(ServicoService.class);
    private final AgendamentoService service =
            new AgendamentoService(repository, clienteService, barbeiroService, servicoService, RELOGIO);

    @BeforeEach
    void prepararCadastros() {
        when(clienteService.encontrar(1L)).thenReturn(new Cliente("João", "21999991234"));
        usarExpediente("09:00", "12:00");
        usarDuracao(30);
        when(repository.save(any(Agendamento.class))).thenAnswer(chamada -> chamada.getArgument(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2027-01-13T10:30", "2027-01-14T10:04"})
    void recusaHorarioQueJaPassou(String inicio) {
        assertRecusado(inicio, "Esse horário já passou.");
    }

    @Test
    void aceitaOMinutoAtualNoFusoDeSaoPaulo() {
        assertThat(agendar("2027-01-14T10:05").fim()).isEqualTo("2027-01-14T10:35");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2027-01-15T08:45", "2027-01-15T11:45", "2027-01-15T12:00"})
    void recusaForaDoExpediente(String inicio) {
        assertRecusado(inicio, "O atendimento precisa caber no expediente do barbeiro, das 09:00 às 12:00.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2027-01-15T09:00", "2027-01-15T11:30"})
    void aceitaOPrimeiroEOUltimoHorarioDoExpediente(String inicio) {
        assertThat(agendar(inicio).inicio()).isEqualTo(inicio);
    }

    @Test
    void recusaAtendimentoQuePassaDaMeiaNoite() {
        usarExpediente("09:00", "23:59");

        assertRecusado("2027-01-15T23:45", "O atendimento precisa caber no expediente do barbeiro, das 09:00 às 23:59.");
    }

    @Test
    void horariosLivresDeHojeComecamDepoisDeAgora() {
        assertThat(horariosLivres(HOJE)).containsExactly("10:15", "10:30", "10:45", "11:00", "11:15", "11:30");
    }

    @Test
    void naoHaHorarioLivreEmDiaQueJaPassou() {
        assertThat(horariosLivres(HOJE.minusDays(1))).isEmpty();
    }

    @Test
    void horariosLivresParamNoFimDoDia() {
        usarExpediente("00:00", "23:59");
        usarDuracao(5);

        assertThat(horariosLivres(HOJE.plusDays(1))).hasSize(96).startsWith("00:00").endsWith("23:45");
    }

    @Test
    void naoMostraHorariosLivresDeBarbeiroDesativado() {
        barbeiroService.encontrar(1L).desativar();

        assertThatThrownBy(() -> service.listarHorariosLivres(1L, HOJE, 1L)).isInstanceOf(RegraNegocioException.class);
    }

    private AgendamentoResponse agendar(String inicio) {
        return service.agendar(new AgendamentoRequest(1L, 1L, 1L, LocalDateTime.parse(inicio)));
    }

    private void assertRecusado(String inicio, String mensagem) {
        assertThatThrownBy(() -> agendar(inicio)).isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
        verify(repository, never()).save(any(Agendamento.class));
    }

    private List<String> horariosLivres(LocalDate data) {
        return service.listarHorariosLivres(1L, data, 1L).stream()
                .map(horario -> horario.inicio().toLocalTime().toString()).toList();
    }

    private void usarExpediente(String inicio, String fim) {
        when(barbeiroService.encontrar(1L))
                .thenReturn(new Barbeiro("Carlos", LocalTime.parse(inicio), LocalTime.parse(fim)));
    }

    private void usarDuracao(int minutos) {
        when(servicoService.encontrar(1L)).thenReturn(new Servico("Corte", minutos, new BigDecimal("45.00")));
    }
}
