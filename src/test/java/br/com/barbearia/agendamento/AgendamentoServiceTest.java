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
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import br.com.barbearia.aviso.Aviso;
import br.com.barbearia.aviso.TipoAviso;
import br.com.barbearia.barbeiro.Barbeiro;
import br.com.barbearia.barbeiro.BarbeiroService;
import br.com.barbearia.barbeiro.DiaDaSemana;
import br.com.barbearia.cliente.Cliente;
import br.com.barbearia.cliente.ClienteService;
import br.com.barbearia.comum.ConflitoException;
import br.com.barbearia.comum.RegraNegocioException;
import br.com.barbearia.fechamento.Calendario;
import br.com.barbearia.fechamento.DataFechada;
import br.com.barbearia.fechamento.DataFechadaService;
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

    private static final String TEM_COMBO = "Corte e Barba juntos têm combo, que sai mais barato. Escolha Combo.";

    private final AgendamentoRepository repository = mock(AgendamentoRepository.class);
    private final ClienteService clienteService = mock(ClienteService.class);
    private final BarbeiroService barbeiroService = mock(BarbeiroService.class);
    private final ServicoService servicoService = mock(ServicoService.class);
    private final DataFechadaService dataFechadaService = mock(DataFechadaService.class);
    private final ApplicationEventPublisher eventos = mock(ApplicationEventPublisher.class);
    private AgendamentoService service;
    private final Servico corte = new Servico("Corte", 30, new BigDecimal("45.00"), Desenho.CORTE);
    private final Servico barba = new Servico("Barba", 20, new BigDecimal("30.00"), Desenho.BARBA);
    private final Servico luzes = new Servico("Luzes", 90, new BigDecimal("150.00"), Desenho.LUZES);
    /** O nome não diz o que ele inclui. Quem diz é o tipo. */
    private final Servico combo = new Servico("Combo", 40, new BigDecimal("70.00"), Desenho.CORTE_E_BARBA);
    private final Servico nevou = new Servico("Nevou", 120, new BigDecimal("180.00"), Desenho.NEVOU);
    private final Servico infantil = new Servico("Corte infantil", 30, new BigDecimal("40.00"), Desenho.CORTE);
    private final Servico sobrancelha = new Servico("Sobrancelha", 10, new BigDecimal("15.00"), Desenho.SOBRANCELHA);

    @BeforeEach
    void prepararCadastros() {
        usarRelogio("2027-01-14T13:05:00Z");
        when(clienteService.encontrar(1L)).thenReturn(new Cliente("João", "21999991234"));
        when(servicoService.encontrar(1L)).thenReturn(corte);
        when(servicoService.encontrar(2L)).thenReturn(barba);
        when(servicoService.encontrar(3L)).thenReturn(luzes);
        when(servicoService.encontrar(4L)).thenReturn(combo);
        when(servicoService.encontrar(5L)).thenReturn(nevou);
        when(servicoService.encontrar(6L)).thenReturn(infantil);
        when(servicoService.encontrar(7L)).thenReturn(sobrancelha);
        usarExpediente("09:00", "12:00");
        fechar();
        when(repository.save(any(Agendamento.class))).thenAnswer(chamada -> chamada.getArgument(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2027-01-13T10:30", "2027-01-14T10:04"})
    void recusaHorarioQueJaPassou(String inicio) {
        assertRecusado(inicio, "Esse horário já passou.");
    }

    @Test
    void aceitaOMinutoAtualNoFusoDeSaoPaulo() {
        usarRelogio("2027-01-14T13:00:00Z");

        assertThat(agendar("2027-01-14T10:00").fim()).isEqualTo("2027-01-14T10:30");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2027-01-15T09:15", "2027-01-15T09:45", "2027-01-15T10:01", "2027-01-15T10:29"})
    void recusaOQueNaoComecaNaHoraCheiaNemNaMeiaHora(String inicio) {
        assertRecusado(inicio, "Os horários começam na hora cheia ou na meia hora, como 09:00 e 09:30. Escolha outro.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2027-01-15T08:30", "2027-01-15T12:00"})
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

        assertRecusado("2027-01-15T23:30", "O atendimento precisa caber no expediente do barbeiro, das 09:00 às 23:59.");
    }

    @Test
    void horariosLivresDeHojeComecamDepoisDeAgora() {
        assertThat(horariosLivres(HOJE)).containsExactly("10:30", "11:00", "11:30");
    }

    @ParameterizedTest
    @CsvSource({
            "09:15, 09:30",
            "09:30, 09:30",
            "09:45, 10:00",
            "09:01, 09:30"})
    void quemEntraForaDaMeiaHoraComecaAAtenderNaSeguinte(String entrada, String primeiro) {
        usarExpediente(entrada, "11:00");

        assertThat(horariosLivres(HOJE.plusDays(1))).startsWith(primeiro).endsWith("10:30")
                .allSatisfy(horario -> assertThat(horario).matches("\\d\\d:[03]0"));
    }

    /** Marcados antes da regra. O das 09:15 ocupa parte das 09:00 e das 09:30, e o das 10:45, das 10:30 e das 11:00. */
    @Test
    void osAntigosForaDaMeiaHoraContinuamOcupandoOTempoDeles() {
        LocalDate amanha = HOJE.plusDays(1);
        List<Agendamento> agenda = List.of(ocupar(amanha, "09:15", 30), ocupar(amanha, "10:45", 20));
        when(repository.buscarAtivos(eq(1L), any(), any())).thenReturn(agenda);

        assertThat(horariosLivres(amanha)).containsExactly("10:00", "11:30");
        for (String ocupado : List.of("09:00", "09:30", "10:30", "11:00")) {
            assertThatThrownBy(() -> agendar(amanha + "T" + ocupado)).isInstanceOf(ConflitoException.class);
        }
        assertThat(agendar(amanha + "T10:00").fim()).isEqualTo(amanha + "T10:30");
    }

    @Test
    void naoHaHorarioLivreEmDiaQueJaPassou() {
        assertThat(horariosLivres(HOJE.minusDays(1))).isEmpty();
    }

    @Test
    void horariosLivresParamNoFimDoDia() {
        usarExpediente("00:00", "23:59");
        usarDuracao(5);

        assertThat(horariosLivres(HOJE.plusDays(1))).hasSize(48).startsWith("00:00").endsWith("23:30");
    }

    /** Amanhã, 15/01/2027, é sexta. */
    @Test
    void naoAgendaNemMostraLivreODiaDaSemanaEmQueOBarbeiroNaoTrabalha() {
        LocalDate sexta = HOJE.plusDays(1);
        usarDias(EnumSet.complementOf(EnumSet.of(DiaDaSemana.SEXTA)));

        assertThat(horariosLivres(sexta)).isEmpty();
        assertThat(diasLivres(HOJE, HOJE.plusDays(7)))
                .containsExactlyElementsOf(HOJE.datesUntil(HOJE.plusDays(8)).filter(dia -> !dia.equals(sexta)).toList());
        assertThat(service.listarDiasFechados(1L, HOJE, HOJE.plusDays(8))).containsExactly(sexta, sexta.plusDays(7));
        assertRecusado("2027-01-15T10:00", "Esse dia está fechado para Carlos. Escolha outra data.");
    }

    @Test
    void naoAgendaNemMostraLivreADataFechada() {
        LocalDate amanha = HOJE.plusDays(1);
        fechar(amanha);

        assertThat(horariosLivres(amanha)).isEmpty();
        assertThat(diasLivres(HOJE, HOJE.plusDays(2))).containsExactly(HOJE, HOJE.plusDays(2));
        assertThat(service.listarDiasFechados(1L, HOJE, HOJE.plusDays(2))).containsExactly(amanha);
        assertRecusado("2027-01-15T10:00", "Esse dia está fechado para Carlos. Escolha outra data.");
        assertThat(agendar("2027-01-16T10:00").inicio()).isEqualTo("2027-01-16T10:00");
    }

    /** Um dia sem vaga não aparece nos livres nem nos fechados. É assim que o site separa os dois. */
    @Test
    void oDiaLotadoNaoEODiaFechado() {
        List<Agendamento> agenda = List.of(ocupar(HOJE.plusDays(1), "09:00", 180));
        when(repository.buscarAtivos(eq(1L), any(), any())).thenReturn(agenda);
        fechar(HOJE.plusDays(2));

        assertThat(diasLivres(HOJE, HOJE.plusDays(3))).containsExactly(HOJE, HOJE.plusDays(3));
        assertThat(service.listarDiasFechados(1L, HOJE, HOJE.plusDays(3))).containsExactly(HOJE.plusDays(2));
    }

    @Test
    void mostraQuemEstaMarcadoEmDiaFechadoSemCancelar() {
        Agendamento naDataFechada = salvo("2027-01-20T10:00", corte);
        Agendamento noDiaDeFolga = salvo("2027-01-17T10:00", corte, barba);
        List<Agendamento> marcados = List.of(noDiaDeFolga, salvo("2027-01-18T10:00", corte), naDataFechada);
        when(repository.buscarAtivosDesde(LocalDateTime.of(2027, 1, 14, 10, 5))).thenReturn(marcados);
        when(dataFechadaService.calendario(HOJE, null))
                .thenReturn(new Calendario(List.of(new DataFechada(LocalDate.of(2027, 1, 20), null, "Feriado"))));
        // Muda o cadastro que os três já usam, como quem edita o barbeiro depois de agendar
        barbeiroService.encontrar(1L).atualizar("Carlos", LocalTime.of(9, 0), LocalTime.of(12, 0),
                EnumSet.range(DiaDaSemana.SEGUNDA, DiaDaSemana.SABADO), Set.of(corte, barba));

        assertThat(service.listarEmDiasFechados()).extracting(ItemDaAgendaResponse::inicio)
                .containsExactly(noDiaDeFolga.getInicio(), naDataFechada.getInicio());
        assertThat(List.of(naDataFechada, noDiaDeFolga)).extracting(Agendamento::getStatus)
                .containsOnly(StatusAgendamento.AGENDADO);
        verifyNoInteractions(eventos);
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
            "3, 2, Carlos não faz Luzes.",
            "2, 3, Carlos não faz Luzes.",
            "1, 1, O serviço principal não pode se repetir nos adicionais."})
    void recusaQualquerServicoQueOBarbeiroNaoFacaEOPrincipalRepetido(long servicoId, long adicionalId, String mensagem) {
        assertRecusadoEmTudo(servicoId, Set.of(adicionalId), mensagem);
    }

    /** O Combo é do tipo corte e barba. Não importa a ordem, nem se é o principal ou um dos adicionais. */
    @ParameterizedTest
    @CsvSource({
            "4, 1,     Combo já inclui Corte. Escolha só um dos dois.",
            "4, 2,     Combo já inclui Barba. Escolha só um dos dois.",
            "1, 4,     Combo já inclui Corte. Escolha só um dos dois.",
            "2, 4,     Combo já inclui Barba. Escolha só um dos dois.",
            "3, 4 & 2, Combo já inclui Barba. Escolha só um dos dois."})
    void recusaJuntoOQueOCorteEBarbaJaInclui(long servicoId, String adicionalIds, String mensagem) {
        usarServicos(corte, barba, luzes, combo);

        assertRecusadoEmTudo(servicoId, ids(adicionalIds), mensagem);
    }

    /** Corte, Corte e barba, Nevou e Luzes mudam o cabelo. Dois do mesmo tipo também não vão juntos. */
    @ParameterizedTest
    @CsvSource({
            "1, 3, Corte e Luzes não podem ir no mesmo agendamento. Escolha só um serviço de cabelo.",
            "3, 1, Luzes e Corte não podem ir no mesmo agendamento. Escolha só um serviço de cabelo.",
            "3, 4, Luzes e Combo não podem ir no mesmo agendamento. Escolha só um serviço de cabelo.",
            "5, 3, Nevou e Luzes não podem ir no mesmo agendamento. Escolha só um serviço de cabelo.",
            "6, 1, Corte infantil e Corte não podem ir no mesmo agendamento. Escolha só um serviço de cabelo."})
    void cadaAgendamentoLevaSoUmServicoDeCabelo(long servicoId, long adicionalId, String mensagem) {
        usarServicos(corte, luzes, combo, nevou, infantil);

        assertRecusadoEmTudo(servicoId, Set.of(adicionalId), mensagem);
    }

    @Test
    void osDeCabeloLevamBarbaESobrancelha() {
        usarExpediente("09:00", "18:00");
        usarServicos(corte, barba, luzes, combo, sobrancelha);

        assertThat(agendarCom(4L, 7L)).isEqualTo("2027-01-15T10:50");
        assertThat(agendarCom(1L, 7L)).isEqualTo("2027-01-15T10:40");
        assertThat(agendarCom(3L, 2L, 7L)).isEqualTo("2027-01-15T12:00");
    }

    /** Corte e barba separados custam R$ 75,00, e o combo, R$ 70,00. */
    @ParameterizedTest
    @CsvSource({"1, 2", "2, 1", "1, 2 & 7", "7, 1 & 2"})
    void comOComboDisponivelCorteEBarbaNaoVaoSeparados(long servicoId, String adicionalIds) {
        oferecerOCombo();
        usarServicos(corte, barba, combo, sobrancelha);

        assertRecusadoEmTudo(servicoId, ids(adicionalIds), TEM_COMBO);
    }

    /** Mesmo sem essa opção marcada no cadastro dele. */
    @Test
    void quemFazCorteEBarbaTambemFazOCombo() {
        oferecerOCombo();
        usarServicos(corte, barba);

        assertRecusadoEmTudo(1L, Set.of(2L), TEM_COMBO);
        assertRecusadoEmTudo(4L, Set.of(7L), "Carlos não faz Sobrancelha.");
        assertThat(service.listarHorariosLivres(1L, HOJE.plusDays(1), 4L, Set.of())).isNotEmpty();
        assertThat(service.listarDiasLivres(1L, HOJE, HOJE.plusDays(1), 4L, Set.of())).contains(HOJE.plusDays(1));
        assertThat(agendarCom(4L)).isEqualTo("2027-01-15T10:40");
    }

    @Test
    void semCorteOuSemBarbaNaoHaCombo() {
        oferecerOCombo();

        usarServicos(corte);
        assertRecusadoEmTudo(4L, Set.of(), "Carlos não faz Combo.");
        usarServicos(barba);
        assertRecusadoEmTudo(4L, Set.of(), "Carlos não faz Combo.");
        usarServicos(nevou);
        assertRecusadoEmTudo(4L, Set.of(), "Carlos não faz Combo.");
        usarServicos(corte, barba);
        combo.desativar();
        assertRecusadoEmTudo(4L, Set.of(), "O serviço Combo está desativado.");
    }

    @Test
    void semOComboCorteEBarbaVoltamAIrSeparados() {
        assertThat(agendarCom(1L, 2L)).as("não há combo no cadastro").isEqualTo("2027-01-15T10:50");

        oferecerOCombo();
        combo.atualizar("Combo", 40, new BigDecimal("75.00"), Desenho.CORTE_E_BARBA);
        assertThat(agendarCom(1L, 2L)).as("o combo custa o mesmo").isEqualTo("2027-01-15T10:50");

        combo.atualizar("Combo", 40, new BigDecimal("74.99"), Desenho.CORTE_E_BARBA);
        assertThatThrownBy(() -> agendarCom(1L, 2L)).isInstanceOf(RegraNegocioException.class);
        combo.desativar();
        assertThat(agendarCom(1L, 2L)).as("o combo foi desativado").isEqualTo("2027-01-15T10:50");
    }

    /** Foi marcado antes de o combo existir. Abrir e cancelar não conferem os serviços de novo. */
    @Test
    void umAntigoDeCorteEBarbaSeparadosContinuaAbrindo() {
        Agendamento antigo = salvo("2027-01-15T10:00", corte, barba);
        usarServicos(corte, barba, combo);
        when(repository.findById(7L)).thenReturn(Optional.of(antigo));
        when(repository.buscarPeloCodigo(any(), any())).thenReturn(Optional.of(antigo));
        when(repository.buscarAgenda(any(), any(), any())).thenReturn(List.of(antigo));

        assertThat(service.buscar(7L).preco()).isEqualByComparingTo("75.00");
        assertThat(service.verPeloCodigo(new MeuHorarioRequest("ABCDE-FGHJK", "21999991234")).servicoNome())
                .isEqualTo("Corte");
        assertThat(service.mostrarAgenda(HOJE, HOJE.plusDays(1), null).agendamentos()).hasSize(1);
        assertThat(service.cancelar(7L).status()).isEqualTo(StatusAgendamento.CANCELADO);
    }

    /** Quem escolheu outro tipo decidiu que o serviço não inclui os dois, mesmo com esse nome. */
    @Test
    void oQueValeEOTipoDoServicoENaoONome() {
        usarServicos(corte, barba, combo);
        combo.atualizar("Corte e barba", 40, new BigDecimal("70.00"), Desenho.GENERICO);

        assertThat(agendarCom(4L, 1L)).isEqualTo("2027-01-15T11:10");
    }

    @Test
    void recusaAdicionalDesativado() {
        barba.desativar();

        assertRecusado(new AgendamentoRequest(1L, 1L, 1L, Set.of(2L), AMANHA_AS_10), "O serviço Barba está desativado.");
    }

    @Test
    void oTempoDosAdicionaisPrecisaCaberNoExpediente() {
        assertThat(agendar("2027-01-15T11:30").fim()).isEqualTo("2027-01-15T12:00");
        assertThat(horariosLivres(HOJE, 2L)).containsExactly("10:30", "11:00");
        assertThatThrownBy(() -> service.agendar(
                new AgendamentoRequest(1L, 1L, 1L, Set.of(2L), LocalDateTime.parse("2027-01-15T11:30"))))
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
        verify(eventos).publishEvent(aviso(TipoAviso.AGENDADO, List.of(), "2027-01-15T10:00"));

        Agendamento salvo = salvo("2027-01-15T11:00", corte, barba);
        when(repository.findById(7L)).thenReturn(Optional.of(salvo));
        service.cancelar(7L);
        assertThatThrownBy(() -> service.cancelar(7L)).isInstanceOf(ConflitoException.class);
        verify(eventos).publishEvent(aviso(TipoAviso.CANCELADO, List.of("Barba"), "2027-01-15T11:00"));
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
        verify(eventos).publishEvent(aviso(TipoAviso.CANCELADO, List.of(), "2027-01-14T10:05"));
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

    private static Aviso aviso(TipoAviso tipo, List<String> adicionais, String inicio) {
        return new Aviso(tipo, "João", "21999991234", "Corte", adicionais, "Carlos", LocalDateTime.parse(inicio));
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

    /** Ao marcar e ao consultar os horários e os dias livres. */
    private void assertRecusadoEmTudo(long servicoId, Set<Long> adicionais, String mensagem) {
        assertRecusado(new AgendamentoRequest(1L, 1L, servicoId, adicionais, AMANHA_AS_10), mensagem);
        assertThatThrownBy(() -> service.listarHorariosLivres(1L, HOJE, servicoId, adicionais))
                .isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
        assertThatThrownBy(() -> service.listarDiasLivres(1L, HOJE, HOJE, servicoId, adicionais))
                .isInstanceOf(RegraNegocioException.class).hasMessage(mensagem);
    }

    private static Set<Long> ids(String texto) {
        return Arrays.stream(texto.split(" & ")).map(Long::valueOf).collect(Collectors.toSet());
    }

    /** Às 10h de amanhã. Devolve a hora em que termina. */
    private LocalDateTime agendarCom(Long servicoId, Long... adicionais) {
        return service.agendar(new AgendamentoRequest(1L, 1L, servicoId, Set.of(adicionais), AMANHA_AS_10)).fim();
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
        return new Agendamento(clienteService.encontrar(1L), null, barbeiroService.encontrar(1L), List.of(servicos),
                LocalDateTime.parse(inicio), "ABCDE-FGHJK");
    }

    private void usarRelogio(String agora) {
        service = new AgendamentoService(repository, clienteService, barbeiroService, servicoService, dataFechadaService,
                Clock.fixed(Instant.parse(agora), ZoneId.of("America/Sao_Paulo")), eventos);
    }

    private void usarExpediente(String inicio, String fim) {
        usar(new Barbeiro("Carlos", LocalTime.parse(inicio), LocalTime.parse(fim), EnumSet.allOf(DiaDaSemana.class),
                Set.of(corte, barba)));
    }

    private void usarDias(Set<DiaDaSemana> dias) {
        usar(new Barbeiro("Carlos", LocalTime.of(9, 0), LocalTime.of(12, 0), dias, Set.of(corte, barba)));
    }

    private void usarServicos(Servico... servicos) {
        Barbeiro atual = barbeiroService.encontrar(1L);
        usar(new Barbeiro("Carlos", atual.getInicioExpediente(), atual.getFimExpediente(), atual.getDias(),
                Set.of(servicos)));
    }

    private void oferecerOCombo() {
        when(servicoService.encontrarCombos()).thenReturn(List.of(combo));
    }

    private void usar(Barbeiro barbeiro) {
        when(barbeiroService.encontrar(1L)).thenReturn(barbeiro);
        when(barbeiroService.encontrarParaAgendar(1L)).thenReturn(barbeiro);
    }

    /** Para a barbearia toda. */
    private void fechar(LocalDate... datas) {
        when(dataFechadaService.calendario(any(), any())).thenReturn(
                new Calendario(Stream.of(datas).map(data -> new DataFechada(data, null, null)).toList()));
    }

    private void usarDuracao(int minutos) {
        corte.atualizar("Corte", minutos, new BigDecimal("45.00"), Desenho.CORTE);
    }
}
