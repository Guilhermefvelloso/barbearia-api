package br.com.barbearia.agendamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import br.com.barbearia.aviso.Aviso;
import br.com.barbearia.aviso.TipoAviso;
import br.com.barbearia.barbeiro.Barbeiro;
import br.com.barbearia.barbeiro.BarbeiroService;
import br.com.barbearia.cliente.Cliente;
import br.com.barbearia.cliente.ClienteService;
import br.com.barbearia.comum.ConflitoException;
import br.com.barbearia.comum.RegraNegocioException;
import br.com.barbearia.servico.Desenho;
import br.com.barbearia.servico.Servico;
import br.com.barbearia.servico.ServicoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;

/** O relógio está parado em 14/01/2027, às 10:05 em São Paulo (13:05 em UTC). */
class AgendamentoServiceTest {

    private static final LocalDate HOJE = LocalDate.of(2027, 1, 14);
    private static final LocalDateTime AMANHA_AS_10 = LocalDateTime.of(2027, 1, 15, 10, 0);
    private static final Clock RELOGIO =
            Clock.fixed(Instant.parse("2027-01-14T13:05:00Z"), ZoneId.of("America/Sao_Paulo"));

    private final AgendamentoRepository repository = mock(AgendamentoRepository.class);
    private final ClienteService clienteService = mock(ClienteService.class);
    private final BarbeiroService barbeiroService = mock(BarbeiroService.class);
    private final ServicoService servicoService = mock(ServicoService.class);
    private final ApplicationEventPublisher eventos = mock(ApplicationEventPublisher.class);
    private final AgendamentoService service =
            new AgendamentoService(repository, clienteService, barbeiroService, servicoService, RELOGIO, eventos);
    private final Servico corte = new Servico("Corte", 30, new BigDecimal("45.00"), Desenho.CORTE);
    private final Servico barba = new Servico("Barba", 20, new BigDecimal("30.00"), Desenho.BARBA);
    private final Servico luzes = new Servico("Luzes", 90, new BigDecimal("150.00"), Desenho.LUZES);

    @BeforeEach
    void prepararCadastros() {
        when(clienteService.encontrar(1L)).thenReturn(new Cliente("João", "21999991234"));
        when(servicoService.encontrar(1L)).thenReturn(corte);
        when(servicoService.encontrar(2L)).thenReturn(barba);
        when(servicoService.encontrar(3L)).thenReturn(luzes);
        usarExpediente("09:00", "12:00");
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

        assertThatThrownBy(() -> service.listarHorariosLivres(1L, HOJE, 1L, Set.of()))
                .isInstanceOf(RegraNegocioException.class);
    }

    /** O barbeiro faz corte e barba, mas não faz luzes. */
    @ParameterizedTest
    @CsvSource({
            "3, 1, Carlos não faz Luzes.",
            "1, 3, Carlos não faz Luzes.",
            "1, 1, O serviço principal não pode se repetir nos adicionais."})
    void recusaQualquerServicoQueOBarbeiroNaoFacaEOPrincipalRepetido(long servicoId, long adicionalId, String mensagem) {
        Set<Long> adicionais = Set.of(adicionalId);

        assertRecusado(new AgendamentoRequest(1L, 1L, servicoId, adicionais, AMANHA_AS_10), mensagem);
        assertThatThrownBy(() -> service.listarHorariosLivres(1L, HOJE, servicoId, adicionais))
                .isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
        assertThatThrownBy(() -> service.listarDiasLivres(1L, HOJE, HOJE, servicoId, adicionais))
                .isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
    }

    @Test
    void recusaAdicionalDesativado() {
        barba.desativar();

        assertRecusado(new AgendamentoRequest(1L, 1L, 1L, Set.of(2L), AMANHA_AS_10), "O serviço Barba está desativado.");
    }

    @Test
    void oTempoDosAdicionaisPrecisaCaberNoExpediente() {
        assertThat(agendar("2027-01-15T11:30").fim()).isEqualTo("2027-01-15T12:00");
        assertThat(horariosLivres(HOJE, 2L)).containsExactly("10:15", "10:30", "10:45", "11:00");
        assertThatThrownBy(() -> service.agendar(
                new AgendamentoRequest(1L, 1L, 1L, Set.of(2L), LocalDateTime.parse("2027-01-15T11:15"))))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O atendimento precisa caber no expediente do barbeiro, das 09:00 às 12:00.");
    }

    /** Ontem já passou, hoje ainda dá, amanhã está lotado e no outro dia sobra um horário só. */
    @Test
    void mostraSoOsDiasComHorarioLivre() {
        LocalDate amanha = HOJE.plusDays(1);
        List<Agendamento> agenda = List.of(ocupar(amanha, "09:00", 90), ocupar(amanha, "10:30", 90),
                ocupar(amanha.plusDays(1), "09:30", 150));
        when(repository.buscarAtivos(eq(1L), any(), any())).thenReturn(agenda);

        assertThat(diasLivres(HOJE.minusDays(1), amanha.plusDays(2)))
                .containsExactly(HOJE, amanha.plusDays(1), amanha.plusDays(2));
        // Com a barba, são 50 minutos: não cabem mais nos 30 que sobravam
        assertThat(diasLivres(HOJE.minusDays(1), amanha.plusDays(2), 2L)).containsExactly(HOJE, amanha.plusDays(2));
    }

    @Test
    void hojeNaoTemMaisVagaDepoisDoUltimoHorario() {
        usarExpediente("07:00", "10:30");

        assertThat(diasLivres(HOJE, HOJE.plusDays(1))).containsExactly(HOJE.plusDays(1));
    }

    @Test
    void anunciaOQueFoiMarcadoECancelado() {
        agendar("2027-01-15T10:00");
        verify(eventos).publishEvent(
                new Aviso(TipoAviso.AGENDADO, "Corte", "Carlos", LocalDateTime.parse("2027-01-15T10:00")));

        Agendamento salvo = salvo("2027-01-15T11:00", corte, barba);
        when(repository.findById(7L)).thenReturn(Optional.of(salvo));
        service.cancelar(7L);
        assertThatThrownBy(() -> service.cancelar(7L)).isInstanceOf(ConflitoException.class);
        verify(eventos).publishEvent(
                new Aviso(TipoAviso.CANCELADO, "Corte + Barba", "Carlos", LocalDateTime.parse("2027-01-15T11:00")));
        verifyNoMoreInteractions(eventos);
    }

    @Test
    void oClienteCancelaPeloCodigoSoOQueAindaNaoComecou() {
        MeuHorarioRequest dados = new MeuHorarioRequest("abcde fghjk", "(21) 99999-1234");
        Agendamento jaComecou = salvo("2027-01-14T10:04", corte);
        Agendamento comecaAgora = salvo("2027-01-14T10:05", corte);
        when(repository.buscarPeloCodigo(Codigo.resumir("ABCDE-FGHJK"), "21999991234"))
                .thenReturn(Optional.of(jaComecou));

        assertThat(service.verPeloCodigo(dados).podeCancelar()).isFalse();
        assertThatThrownBy(() -> service.cancelarPeloCodigo(dados)).isInstanceOf(RegraNegocioException.class)
                .hasMessage("Esse horário já passou e não pode mais ser cancelado.");
        verifyNoInteractions(eventos);

        when(repository.buscarPeloCodigo(Codigo.resumir("ABCDE-FGHJK"), "21999991234"))
                .thenReturn(Optional.of(comecaAgora));

        assertThat(service.verPeloCodigo(dados).podeCancelar()).isTrue();
        assertThat(service.cancelarPeloCodigo(dados)).returns(StatusAgendamento.CANCELADO, MeuHorarioResponse::status)
                .returns(false, MeuHorarioResponse::podeCancelar);
        verify(eventos).publishEvent(
                new Aviso(TipoAviso.CANCELADO, "Corte", "Carlos", LocalDateTime.parse("2027-01-14T10:05")));
    }

    @ParameterizedTest
    @CsvSource({
            "2027-01-15, 2027-01-14, O último dia não pode ser antes do primeiro.",
            "2027-01-15, 2027-02-15, Escolha no máximo 31 dias."})
    void recusaPeriodoInvalidoNaAgendaENosDiasLivres(LocalDate de, LocalDate ate, String mensagem) {
        assertThatThrownBy(() -> service.mostrarAgenda(de, ate, null))
                .isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
        assertThatThrownBy(() -> diasLivres(de, ate))
                .isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
    }

    private AgendamentoResponse agendar(String inicio) {
        return service.agendar(soCorte(inicio));
    }

    private AgendamentoRequest soCorte(String inicio) {
        return new AgendamentoRequest(1L, 1L, 1L, null, LocalDateTime.parse(inicio));
    }

    private void assertRecusado(String inicio, String mensagem) {
        assertRecusado(soCorte(inicio), mensagem);
    }

    private void assertRecusado(AgendamentoRequest dados, String mensagem) {
        assertThatThrownBy(() -> service.agendar(dados)).isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
        verify(repository, never()).save(any(Agendamento.class));
        verifyNoInteractions(eventos);
    }

    private List<String> horariosLivres(LocalDate data, Long... adicionais) {
        return service.listarHorariosLivres(1L, data, 1L, Set.of(adicionais)).stream()
                .map(horario -> horario.inicio().toLocalTime().toString()).toList();
    }

    private List<LocalDate> diasLivres(LocalDate de, LocalDate ate, Long... adicionais) {
        return service.listarDiasLivres(1L, de, ate, 1L, Set.of(adicionais));
    }

    private Agendamento ocupar(LocalDate dia, String hora, int minutos) {
        return salvo(dia + "T" + hora, new Servico("Outro", minutos, BigDecimal.TEN, Desenho.GENERICO));
    }

    private Agendamento salvo(String inicio, Servico... servicos) {
        return new Agendamento(clienteService.encontrar(1L), barbeiroService.encontrar(1L), List.of(servicos),
                LocalDateTime.parse(inicio), "ABCDE-FGHJK");
    }

    private void usarExpediente(String inicio, String fim) {
        when(barbeiroService.encontrar(1L)).thenReturn(
                new Barbeiro("Carlos", LocalTime.parse(inicio), LocalTime.parse(fim), Set.of(corte, barba)));
    }

    private void usarDuracao(int minutos) {
        corte.atualizar("Corte", minutos, new BigDecimal("45.00"), Desenho.CORTE);
    }
}
