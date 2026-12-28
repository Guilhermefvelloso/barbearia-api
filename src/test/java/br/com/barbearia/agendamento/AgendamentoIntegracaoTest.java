package br.com.barbearia.agendamento;

import static br.com.barbearia.TamanhoDasRespostasTest.LIMITE_DA_VERCEL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import br.com.barbearia.ComoAdministrador;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Sobe a API com um PostgreSQL descartável. É ignorado se o Docker estiver fechado.
 * O relógio está parado em 14/01/2027, às 10:05 em São Paulo. Carlos faz tudo; Pedro só não faz sobrancelha.
 * Os dois trabalham todos os dias. Os dias fechados estão em FechamentoIntegracaoTest.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ComoAdministrador.class)
@Testcontainers(disabledWithoutDocker = true)
@Sql(statements = """
        TRUNCATE agendamentos_adicionais, agendamentos, datas_fechadas, barbeiros_dias, barbeiros_servicos, clientes,
        barbeiros, servicos RESTART IDENTITY;
        INSERT INTO clientes (nome, telefone) VALUES ('João', '21999991234');
        INSERT INTO barbeiros (nome, inicio_expediente, fim_expediente)
        VALUES ('Carlos', '09:00', '18:00'), ('Pedro', '09:00', '11:00');
        INSERT INTO servicos (nome, duracao_minutos, preco)
        VALUES ('Corte', 30, 45.00), ('Sobrancelha', 10, 15.00), ('Corte e barba', 60, 80.00);
        INSERT INTO barbeiros_servicos (barbeiro_id, servico_id)
        VALUES (1, 1), (1, 2), (1, 3), (2, 1), (2, 3);
        INSERT INTO barbeiros_dias (barbeiro_id, dia) SELECT id, unnest(ARRAY ['SEGUNDA', 'TERCA', 'QUARTA', 'QUINTA',
        'SEXTA', 'SABADO', 'DOMINGO']) FROM barbeiros;""")
class AgendamentoIntegracaoTest {

    private static final long CARLOS = 1;
    private static final long PEDRO = 2;
    private static final long CORTE = 1;
    private static final long SOBRANCELHA = 2;
    private static final long CORTE_E_BARBA = 3;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17");

    @TestConfiguration
    static class RelogioParado {

        @Bean
        @Primary
        Clock relogioDeTeste() {
            return Clock.fixed(Instant.parse("2027-01-14T13:05:00Z"), ZoneId.of("America/Sao_Paulo"));
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transacao;

    @Test
    void agendaEBuscaPorId() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-15T14:00")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/agendamentos/1"));

        mvc.perform(get("/agendamentos/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clienteNome").value("João"))
                .andExpect(jsonPath("$.barbeiroNome").value("Carlos"))
                .andExpect(jsonPath("$.servicoNome").value("Corte"))
                .andExpect(jsonPath("$.inicio").value("2027-01-15T14:00"))
                .andExpect(jsonPath("$.fim").value("2027-01-15T14:30"))
                .andExpect(jsonPath("$.preco").value(45.0))
                .andExpect(jsonPath("$.status").value("AGENDADO"));

        mvc.perform(get("/agendamentos/2")).andExpect(status().isNotFound());
    }

    @Test
    void mantemOPrecoEOFimDoMomentoEmQueFoiMarcado() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-15T14:00").andExpect(status().isCreated());

        mvc.perform(put("/servicos/1").contentType(MediaType.APPLICATION_JSON).content("""
                {"nome": "Corte", "duracaoMinutos": 50, "preco": 60.00, "desenho": "CORTE"}"""))
                .andExpect(status().isOk());

        mvc.perform(get("/agendamentos/1"))
                .andExpect(jsonPath("$.preco").value(45.0))
                .andExpect(jsonPath("$.fim").value("2027-01-15T14:30"));
    }

    @Test
    void editarOBarbeiroNaoMudaOQueJaFoiMarcado() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-15T17:00").andExpect(status().isCreated());

        // Agora ele sai ao meio-dia e não faz mais corte
        mvc.perform(put("/barbeiros/1").contentType(MediaType.APPLICATION_JSON).content("""
                {"nome": "Carlos", "inicioExpediente": "09:00", "fimExpediente": "12:00", "dias": ["SEXTA"],
                 "servicoIds": [2]}"""))
                .andExpect(status().isOk());

        agendaDoCarlos()
                .andExpect(jsonPath("$[*].servicoNome", contains("Corte")))
                .andExpect(jsonPath("$[*].inicio", contains("2027-01-15T17:00")))
                .andExpect(jsonPath("$[*].fim", contains("2027-01-15T17:30")))
                .andExpect(jsonPath("$[*].status", contains("AGENDADO")));
        agendar(CARLOS, CORTE, "2027-01-15T10:00").andExpect(status().is(422));
        cancelar(1).andExpect(status().isOk());
    }

    @Test
    void somaOPrecoEOTempoDosAdicionaisEBloqueiaOTempoTodo() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-15T14:00", SOBRANCELHA, CORTE_E_BARBA)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.servicoNome").value("Corte"))
                .andExpect(jsonPath("$.adicionais[*].nome", contains("Corte e barba", "Sobrancelha")))
                .andExpect(jsonPath("$.fim").value("2027-01-15T15:40"))
                .andExpect(jsonPath("$.preco").value(140.0));

        mvc.perform(get("/agendamentos/1"))
                .andExpect(jsonPath("$.adicionais[*].id", contains(3, 2)))
                .andExpect(jsonPath("$.fim").value("2027-01-15T15:40"));
        agenda("2027-01-15", "2027-01-15", null)
                .andExpect(jsonPath("$.valorPrevisto").value(140.0))
                .andExpect(jsonPath("$.agendamentos[0].adicionais[*].desenho", contains("GENERICO", "GENERICO")));
        mvc.perform(get("/agendamentos/recentes"))
                .andExpect(jsonPath("$[0].adicionais[*].nome", contains("Corte e barba", "Sobrancelha")));

        // Os últimos 10 minutos são só da sobrancelha
        agendar(CARLOS, CORTE, "2027-01-15T15:30").andExpect(status().isConflict());
        assertThatThrownBy(() -> inserirDireto("2027-01-15 15:30", "2027-01-15 16:00"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ex_agendamentos_sobrepostos");
        inserirDireto("2027-01-15 15:40", "2027-01-15 16:10");
    }

    @Test
    void recusaAdicionalInexistenteRepetidoOuQueOBarbeiroNaoFaz() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-15T14:00", 99)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Serviço 99 não encontrado."));
        agendar(CARLOS, CORTE, "2027-01-15T14:00", SOBRANCELHA, CORTE)
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail").value("O serviço principal não pode se repetir nos adicionais."));
        agendar(PEDRO, CORTE, "2027-01-15T10:00", SOBRANCELHA)
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail").value("Pedro não faz Sobrancelha."));

        // O mesmo adicional duas vezes conta uma vez só
        agendar(CARLOS, CORTE, "2027-01-15T14:00", SOBRANCELHA, SOBRANCELHA)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fim").value("2027-01-15T14:40"));
        agendaDoCarlos().andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void listaAAgendaDoDiaEmOrdemDeHorario() throws Exception {
        for (String inicio : List.of("2027-01-15T15:00", "2027-01-15T09:00", "2027-01-15T14:00", "2027-01-16T10:00")) {
            agendar(CARLOS, CORTE, inicio).andExpect(status().isCreated());
        }
        agendar(PEDRO, CORTE, "2027-01-15T10:00").andExpect(status().isCreated());

        agendaDoCarlos().andExpect(jsonPath("$[*].inicio",
                contains("2027-01-15T09:00", "2027-01-15T14:00", "2027-01-15T15:00")));
    }

    @Test
    void aAgendaJuntaOsBarbeirosEmOrdemESomaSoOsAtivos() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-16T09:00").andExpect(status().isCreated());
        agendar(PEDRO, CORTE, "2027-01-15T10:00").andExpect(status().isCreated());
        agendar(CARLOS, CORTE, "2027-01-15T10:00").andExpect(status().isCreated());
        agendar(CARLOS, SOBRANCELHA, "2027-01-15T09:00").andExpect(status().isCreated());
        agendar(CARLOS, CORTE, "2027-01-15T15:00").andExpect(status().isCreated());
        agendar(CARLOS, CORTE, "2027-01-17T09:00").andExpect(status().isCreated());
        cancelar(5).andExpect(status().isOk());

        agenda("2027-01-15", "2027-01-16", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.valorPrevisto").value(150.0))
                .andExpect(jsonPath("$.agendamentos[*].id", contains(4, 3, 2, 1)))
                .andExpect(jsonPath("$.agendamentos[0].clienteNome").value("João"))
                .andExpect(jsonPath("$.agendamentos[0].clienteTelefone").value("21999991234"))
                .andExpect(jsonPath("$.agendamentos[0].servicoNome").value("Sobrancelha"))
                .andExpect(jsonPath("$.agendamentos[0].servicoDesenho").value("GENERICO"))
                .andExpect(jsonPath("$.agendamentos[0].barbeiroNome").value("Carlos"))
                .andExpect(jsonPath("$.agendamentos[0].fim").value("2027-01-15T09:10"))
                .andExpect(jsonPath("$.agendamentos[0].preco").value(15.0));

        agenda("2027-01-15", "2027-01-16", PEDRO)
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.valorPrevisto").value(45.0))
                .andExpect(jsonPath("$.agendamentos[*].id", contains(2)));
    }

    @Test
    void aAgendaVaziaSomaZeroEOPeriodoInvalidoERecusado() throws Exception {
        agenda("2027-01-15", "2027-01-15", null)
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.valorPrevisto").value(0))
                .andExpect(jsonPath("$.agendamentos", empty()));

        agenda("2027-01-15", "2027-01-14", null).andExpect(status().is(422));
        agenda("2027-01-15", "amanha", null).andExpect(status().isBadRequest());
    }

    /** O pior caso: o máximo de linhas, todas com nomes de 100 letras e com três adicionais. */
    @Test
    void aAgendaCheiaCabeNaVercelEAcimaDissoPedeMenosDias() throws Exception {
        jdbc.execute("""
                UPDATE clientes SET nome = repeat('ã', 100);
                UPDATE barbeiros SET nome = repeat('ã', 100);
                UPDATE servicos SET nome = repeat('ã', 100);
                INSERT INTO servicos (nome, duracao_minutos, preco) VALUES (repeat('ã', 100), 5, 10.00);
                INSERT INTO agendamentos (cliente_id, barbeiro_id, servico_id, inicio, fim, preco)
                SELECT 1, 1, 1, inicio, inicio + interval '5 minutes', 45.00
                FROM generate_series(timestamp '2027-02-01', timestamp '2027-02-28', interval '5 minutes') inicio
                LIMIT 2500;
                INSERT INTO agendamentos_adicionais SELECT a.id, s FROM agendamentos a, generate_series(2, 4) s""");

        String cheia = agenda("2027-02-01", "2027-02-28", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(AgendamentoService.MAXIMO_NA_AGENDA))
                .andExpect(jsonPath("$.agendamentos[2499].adicionais.length()").value(3))
                .andReturn().getResponse().getContentAsString();
        assertThat(cheia.getBytes(StandardCharsets.UTF_8)).hasSizeLessThan(LIMITE_DA_VERCEL);

        inserirDireto("2027-02-28T10:00", "2027-02-28T10:30");
        agenda("2027-02-01", "2027-02-28", null).andExpect(status().is(422)).andExpect(jsonPath("$.detail")
                .value("São agendamentos demais para mostrar de uma vez. Escolha menos dias."));
        agenda("2027-02-28", "2027-02-28", null).andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void aAgendaMostraOBarbeiroDesativadoQueAindaTemHorarioMarcado() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-15T14:00").andExpect(status().isCreated());
        mvc.perform(delete("/barbeiros/1")).andExpect(status().isNoContent());

        agenda("2027-01-15", "2027-01-15", null)
                .andExpect(jsonPath("$.agendamentos[*].barbeiroNome", contains("Carlos")));
    }

    @Test
    void osProximosContamSoOsAtivosQueAindaVaoComecarEm30DiasDoBarbeiroEscolhido() throws Exception {
        inserirDireto("2027-01-14 10:00", "2027-01-14 10:30"); // já começou
        inserirDireto("2027-02-12 17:30", "2027-02-12 18:00"); // último horário do 30º dia
        inserirDireto("2027-02-13 09:00", "2027-02-13 09:30"); // 31º dia
        agendar(PEDRO, CORTE, "2027-01-20T10:00").andExpect(status().isCreated());
        agendar(CARLOS, CORTE, "2027-01-25T14:00").andExpect(status().isCreated());
        agendar(CARLOS, CORTE, "2027-01-15T14:00").andExpect(status().isCreated());
        cancelar(6).andExpect(status().isOk());

        proximos(null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.primeiro.id").value(4))
                .andExpect(jsonPath("$.primeiro.inicio").value("2027-01-20T10:00"));
        proximos(CARLOS)
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.primeiro.id").value(5));
        proximos(PEDRO)
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.primeiro.barbeiroNome").value("Pedro"));
    }

    @Test
    void osProximosIncluemHojeEOHorarioQueComecaAgora() throws Exception {
        inserirDireto("2027-01-14 10:05", "2027-01-14 10:35");
        inserirDireto("2027-01-14 16:00", "2027-01-14 16:30");

        proximos(null)
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.primeiro.inicio").value("2027-01-14T10:05"));
    }

    @Test
    void semProximosOTotalEZeroENaoHaPrimeiro() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-20T14:00").andExpect(status().isCreated());

        proximos(PEDRO)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.primeiro").value(nullValue()));
    }

    @Test
    void osRecentesVemDoMaisNovoParaOMaisAntigoEAvisamOQueFoiCancelado() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-20T14:00").andExpect(status().isCreated());
        agendar(PEDRO, CORTE, "2027-01-15T10:00").andExpect(status().isCreated());
        cancelar(1).andExpect(status().isOk());

        mvc.perform(get("/agendamentos/recentes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(2, 1)))
                .andExpect(jsonPath("$[*].status", contains("AGENDADO", "CANCELADO")));
    }

    /** O primeiro foi marcado antes de os horários serem só de meia em meia hora. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "no começo,     1, 14:15, 14:45, 2027-01-15T14:00",
            "no meio,       2, 13:45, 14:45, 2027-01-15T14:00",
            "no fim,        1, 13:45, 14:15, 2027-01-15T14:00",
            "mesmo horário, 1, 14:00, 14:30, 2027-01-15T14:00",
            "em volta,      3, 14:15, 14:45, 2027-01-15T14:00"})
    void recusaHorarioSobreposto(String caso, long servicoId, String de, String ate, String inicio) throws Exception {
        inserirDireto("2027-01-15 " + de, "2027-01-15 " + ate);

        agendar(CARLOS, servicoId, inicio)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("O barbeiro já tem um agendamento nesse horário."));
    }

    @Test
    void recusaOQueNaoComecaNaHoraCheiaNemNaMeiaHora() throws Exception {
        String recusa = "Os horários começam na hora cheia ou na meia hora, como 09:00 e 09:30. Escolha outro.";

        for (String inicio : List.of("2027-01-15T09:15", "2027-01-15T14:45", "2027-01-15T14:01")) {
            agendar(CARLOS, CORTE, inicio)
                    .andExpect(status().is(422)).andExpect(jsonPath("$.detail").value(recusa));
            agendarPorTelefone("Maria", "21988887777", inicio)
                    .andExpect(status().is(422)).andExpect(jsonPath("$.detail").value(recusa));
        }
        mvc.perform(get("/clientes")).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void osAntigosForaDaMeiaHoraContinuamNaAgendaEPodemSerCancelados() throws Exception {
        inserirDireto("2027-01-15 09:15", "2027-01-15 09:45");

        agendaDoCarlos().andExpect(jsonPath("$[*].inicio", contains("2027-01-15T09:15")));
        horariosLivres(CARLOS, CORTE).andExpect(jsonPath("$[0].inicio").value("2027-01-15T10:00"));
        cancelar(1).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELADO"));
        horariosLivres(CARLOS, CORTE).andExpect(jsonPath("$[0].inicio").value("2027-01-15T09:00"));
    }

    @Test
    void aceitaHorariosEncostados() throws Exception {
        for (String inicio : List.of("2027-01-15T14:00", "2027-01-15T14:30", "2027-01-15T13:30")) {
            agendar(CARLOS, CORTE, inicio).andExpect(status().isCreated());
        }
    }

    @Test
    void aceitaOMesmoHorarioComBarbeirosDiferentes() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-15T10:00").andExpect(status().isCreated());
        agendar(PEDRO, CORTE, "2027-01-15T10:00").andExpect(status().isCreated());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "já passou,          2027-01-14T10:00",
            "antes de abrir,     2027-01-15T08:30",
            "termina após fechar, 2027-01-15T18:00"})
    void recusaPassadoEForaDoExpediente(String caso, String inicio) throws Exception {
        agendar(CARLOS, CORTE, inicio).andExpect(status().is(422));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/barbeiros/1", "/servicos/1"})
    void recusaBarbeiroOuServicoDesativado(String cadastro) throws Exception {
        mvc.perform(delete(cadastro)).andExpect(status().isNoContent());

        agendar(CARLOS, CORTE, "2027-01-15T14:00").andExpect(status().is(422));
    }

    @Test
    void recusaServicoQueOBarbeiroNaoFaz() throws Exception {
        String recusa = "Pedro não faz Sobrancelha.";

        agendar(PEDRO, SOBRANCELHA, "2027-01-15T10:00")
                .andExpect(status().is(422)).andExpect(jsonPath("$.detail").value(recusa));
        agendarPorTelefone("Maria", "21988887777", PEDRO, SOBRANCELHA, "2027-01-15T10:00")
                .andExpect(status().is(422)).andExpect(jsonPath("$.detail").value(recusa));
        horariosLivres(PEDRO, SOBRANCELHA)
                .andExpect(status().is(422)).andExpect(jsonPath("$.detail").value(recusa));

        horariosLivres(CARLOS, SOBRANCELHA).andExpect(status().isOk());
        agendar(CARLOS, SOBRANCELHA, "2027-01-15T10:00").andExpect(status().isCreated());
        mvc.perform(get("/clientes")).andExpect(jsonPath("$[*].nome", contains("João")));
    }

    @Test
    void recusaCadastroInexistenteECamposInvalidos() throws Exception {
        agendar(99, CORTE, "2027-01-15T14:00")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Barbeiro 99 não encontrado."));

        mvc.perform(post("/agendamentos").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.length()").value(4));

        agendar(CARLOS, CORTE, "2027-02-30T14:00").andExpect(status().isBadRequest());
        agendar(CARLOS, CORTE, "2027-01-15T14:00:00Z").andExpect(status().isBadRequest());
    }

    @Test
    void cancelaMantendoORegistroELiberaOHorario() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-15T14:00").andExpect(status().isCreated());

        cancelar(1).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELADO"));
        cancelar(1).andExpect(status().isConflict());
        mvc.perform(get("/agendamentos/1")).andExpect(jsonPath("$.status").value("CANCELADO"));

        agendar(CARLOS, CORTE, "2027-01-15T14:00").andExpect(status().isCreated());
        agendaDoCarlos().andExpect(jsonPath("$[*].id", contains(2)));
    }

    @Test
    void agendaPorTelefoneCadastrandoQuemENovo() throws Exception {
        agendarPorTelefone("Maria", "(21) 98888-7777", "2027-01-15T14:00")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/agendamentos/1"))
                .andExpect(jsonPath("$.barbeiroNome").value("Carlos"))
                .andExpect(jsonPath("$.servicoNome").value("Corte"))
                .andExpect(jsonPath("$.fim").value("2027-01-15T14:30"))
                .andExpect(jsonPath("$.preco").value(45.0));

        agendaDoCarlos().andExpect(jsonPath("$[*].clienteNome", contains("Maria")));
    }

    @Test
    void reconheceOTelefoneSemMostrarNemTrocarONomeGuardado() throws Exception {
        for (String inicio : List.of("2027-01-15T14:00", "2027-01-15T15:00")) {
            agendarPorTelefone("Outro nome", "(21) 99999-1234", inicio)
                    .andExpect(status().isCreated())
                    .andExpect(content().string(not(containsString("João"))));
        }

        agendaDoCarlos().andExpect(jsonPath("$[*].clienteNome", contains("João", "João")));
        mvc.perform(get("/clientes")).andExpect(jsonPath("$[*].nome", contains("João")));
    }

    @Test
    void naoCadastraOClienteQuandoOHorarioERecusado() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-15T14:00").andExpect(status().isCreated());

        agendarPorTelefone("Maria", "21988887777", "2027-01-15T14:00").andExpect(status().isConflict());
        agendarPorTelefone("Maria", "21988887777", "2027-01-15T20:00").andExpect(status().is(422));

        mvc.perform(get("/clientes")).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void mostraOsCamposInvalidosDoClienteAoAgendarPorTelefone() throws Exception {
        agendarPorTelefone(" ", "123", "2027-01-15T14:00")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos['cliente.nome']").value("Informe o nome"))
                .andExpect(jsonPath("$.campos['cliente.telefone']").exists());
    }

    @Test
    void naoExcluiClienteComAgendamentos() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-15T14:00").andExpect(status().isCreated());

        mvc.perform(delete("/clientes/1")).andExpect(status().isConflict());
        mvc.perform(get("/clientes/1")).andExpect(status().isOk());
    }

    @Test
    void mostraOsHorariosLivresComAAgendaVaziaParcialECheia() throws Exception {
        horariosLivresDoPedro().andExpect(jsonPath("$[*].inicio", contains("2027-01-15T09:00", "2027-01-15T09:30",
                "2027-01-15T10:00", "2027-01-15T10:30")));

        agendar(PEDRO, CORTE, "2027-01-15T09:30").andExpect(status().isCreated());
        horariosLivresDoPedro()
                .andExpect(jsonPath("$[*].inicio",
                        contains("2027-01-15T09:00", "2027-01-15T10:00", "2027-01-15T10:30")))
                .andExpect(jsonPath("$[0].fim").value("2027-01-15T09:30"));

        for (String inicio : List.of("2027-01-15T09:00", "2027-01-15T10:00", "2027-01-15T10:30")) {
            agendar(PEDRO, CORTE, inicio).andExpect(status().isCreated());
        }
        horariosLivresDoPedro().andExpect(status().isOk()).andExpect(jsonPath("$", empty()));

        cancelar(1).andExpect(status().isOk());
        horariosLivresDoPedro().andExpect(jsonPath("$[*].inicio", contains("2027-01-15T09:30")));
    }

    /** O expediente do Pedro tem 2 horas, e corte com barba mais um corte ocupam uma e meia. */
    @Test
    void osHorariosLivresContamOTempoDosAdicionais() throws Exception {
        horariosLivres(PEDRO, CORTE_E_BARBA, CORTE)
                .andExpect(jsonPath("$[*].inicio", contains("2027-01-15T09:00", "2027-01-15T09:30")))
                .andExpect(jsonPath("$[0].fim").value("2027-01-15T10:30"));

        agendar(PEDRO, CORTE, "2027-01-15T10:30").andExpect(status().isCreated());
        horariosLivres(PEDRO, CORTE_E_BARBA, CORTE)
                .andExpect(jsonPath("$[*].inicio", contains("2027-01-15T09:00")));

        horariosLivres(PEDRO, CORTE_E_BARBA, SOBRANCELHA).andExpect(status().is(422));

        // Vazio é nenhum, como o site envia. Com um número faltando, o erro é de quem chamou, e não do servidor.
        mvc.perform(get("/barbeiros/2/horarios-livres?data=2027-01-15&servicoId=1&adicionalIds="))
                .andExpect(status().isOk());
        mvc.perform(get("/barbeiros/2/horarios-livres?data=2027-01-15&servicoId=1&adicionalIds=2,"))
                .andExpect(status().isBadRequest());
    }

    /** Hoje são 10:05, e o expediente do Pedro termina às 11:00. */
    @Test
    void mostraOsDiasQueAindaTemHorarioLivre() throws Exception {
        diasLivres(PEDRO, "2027-01-13", "2027-01-17", CORTE)
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        ["2027-01-14", "2027-01-15", "2027-01-16", "2027-01-17"]"""));
        diasLivres(PEDRO, "2027-01-13", "2027-01-17", CORTE_E_BARBA)
                .andExpect(jsonPath("$", contains("2027-01-15", "2027-01-16", "2027-01-17")));

        agendar(PEDRO, CORTE_E_BARBA, "2027-01-15T09:00").andExpect(status().isCreated());
        agendar(PEDRO, CORTE_E_BARBA, "2027-01-15T10:00").andExpect(status().isCreated());
        agendar(PEDRO, CORTE, "2027-01-16T10:30").andExpect(status().isCreated());
        diasLivres(PEDRO, "2027-01-15", "2027-01-17", CORTE)
                .andExpect(jsonPath("$", contains("2027-01-16", "2027-01-17")));
        diasLivres(PEDRO, "2027-01-15", "2027-01-17", CORTE_E_BARBA, CORTE)
                .andExpect(jsonPath("$", contains("2027-01-16", "2027-01-17")));
        diasLivres(CARLOS, "2027-01-15", "2027-01-15", CORTE).andExpect(jsonPath("$", contains("2027-01-15")));

        cancelar(1).andExpect(status().isOk());
        diasLivres(PEDRO, "2027-01-15", "2027-01-15", CORTE).andExpect(jsonPath("$", contains("2027-01-15")));
        diasLivres(PEDRO, "2027-01-15", "2027-02-15", CORTE).andExpect(status().is(422));
        diasLivres(PEDRO, "2027-01-15", "2027-01-15", SOBRANCELHA).andExpect(status().is(422));
    }

    @RepeatedTest(20)
    void soUmDeDoisPedidosSimultaneosConsegueOHorario() throws Exception {
        CyclicBarrier largada = new CyclicBarrier(2);
        Callable<Integer> pedido = () -> {
            largada.await(10, TimeUnit.SECONDS);
            return statusAoAgendar("2027-01-15T14:00");
        };

        try (ExecutorService pessoas = Executors.newFixedThreadPool(2)) {
            List<Future<Integer>> respostas = pessoas.invokeAll(List.of(pedido, pedido));

            assertThat(List.of(respostas.get(0).get(), respostas.get(1).get())).containsExactlyInAnyOrder(201, 409);
        }
        agendaDoCarlos().andExpect(jsonPath("$.length()").value(1));
    }

    /** Aqui a consulta do service não vê nada, porque o outro ainda não foi confirmado. Só o banco pode recusar. */
    @Test
    void aRestricaoDoBancoRecusaOQueOServiceNaoTemComoVer() {
        CompletableFuture<Integer> pedido = transacao.execute(status -> {
            inserirDireto("2027-01-15 14:15", "2027-01-15 14:45");
            CompletableFuture<Integer> emEspera = CompletableFuture.supplyAsync(() -> statusAoAgendar("2027-01-15T14:00"));
            esperarUmPedidoTravar();
            return emEspera;
        });

        assertThat(pedido).succeedsWithin(10, TimeUnit.SECONDS).isEqualTo(409);
    }

    /** Sem os adicionais, o pedido terminaria às 14:30 e não encostaria no outro. */
    @Test
    void aRestricaoDoBancoVeOTempoDosAdicionais() {
        CompletableFuture<Integer> pedido = transacao.execute(status -> {
            inserirDireto("2027-01-15 14:30", "2027-01-15 15:00");
            CompletableFuture<Integer> emEspera =
                    CompletableFuture.supplyAsync(() -> statusAoAgendar("2027-01-15T14:00", SOBRANCELHA));
            esperarUmPedidoTravar();
            return emEspera;
        });

        assertThat(pedido).succeedsWithin(10, TimeUnit.SECONDS).isEqualTo(409);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM agendamentos_adicionais", Integer.class)).isZero();
    }

    /** Cada um espera o outro terminar. O pedido espera há mais tempo, então é ele que o PostgreSQL desfaz. */
    @Test
    void respondeConflitoQuandoOBancoDesfazUmDeadlock() {
        CompletableFuture<Integer> pedido = transacao.execute(status -> {
            jdbc.execute("SET LOCAL deadlock_timeout = '1min'");
            inserirDireto("2027-01-15 13:45", "2027-01-15 14:15");
            CompletableFuture<Integer> emEspera = CompletableFuture.supplyAsync(() -> statusAoAgendar("2027-01-15T14:00"));
            esperarUmPedidoTravar();
            inserirDireto("2027-01-15 14:15", "2027-01-15 14:45");
            return emEspera;
        });

        assertThat(pedido).succeedsWithin(10, TimeUnit.SECONDS).isEqualTo(409);
    }

    private ResultActions agendar(long barbeiroId, long servicoId, String inicio, long... adicionais) throws Exception {
        return mvc.perform(post("/agendamentos").contentType(MediaType.APPLICATION_JSON).content("""
                {"clienteId": 1, "barbeiroId": %d, "servicoId": %d, "adicionalIds": %s, "inicio": "%s"}"""
                .formatted(barbeiroId, servicoId, Arrays.toString(adicionais), inicio)));
    }

    private ResultActions agendarPorTelefone(String nome, String telefone, String inicio) throws Exception {
        return agendarPorTelefone(nome, telefone, CARLOS, CORTE, inicio);
    }

    private ResultActions agendarPorTelefone(String nome, String telefone, long barbeiroId, long servicoId,
            String inicio) throws Exception {
        return mvc.perform(post("/agendamentos/por-telefone").contentType(MediaType.APPLICATION_JSON).content("""
                {"cliente": {"nome": "%s", "telefone": "%s"}, "barbeiroId": %d, "servicoId": %d, "inicio": "%s"}"""
                .formatted(nome, telefone, barbeiroId, servicoId, inicio)));
    }

    private int statusAoAgendar(String inicio, long... adicionais) {
        try {
            return agendar(CARLOS, CORTE, inicio, adicionais).andReturn().getResponse().getStatus();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private ResultActions cancelar(long id) throws Exception {
        return mvc.perform(patch("/agendamentos/{id}/cancelar", id));
    }

    private ResultActions agenda(String de, String ate, Long barbeiroId) throws Exception {
        MockHttpServletRequestBuilder pedido = get("/agendamentos/agenda").param("de", de).param("ate", ate);
        return mvc.perform(barbeiroId == null ? pedido : pedido.param("barbeiroId", barbeiroId.toString()));
    }

    private ResultActions proximos(Long barbeiroId) throws Exception {
        MockHttpServletRequestBuilder pedido = get("/agendamentos/proximos");
        return mvc.perform(barbeiroId == null ? pedido : pedido.param("barbeiroId", barbeiroId.toString()));
    }

    private ResultActions agendaDoCarlos() throws Exception {
        return mvc.perform(get("/agendamentos").param("barbeiroId", "1").param("data", "2027-01-15"));
    }

    private ResultActions horariosLivresDoPedro() throws Exception {
        return horariosLivres(PEDRO, CORTE);
    }

    private ResultActions horariosLivres(long barbeiroId, long servicoId, long... adicionais) throws Exception {
        return mvc.perform(comServicos(get("/barbeiros/{id}/horarios-livres", barbeiroId)
                .param("data", "2027-01-15"), servicoId, adicionais));
    }

    private ResultActions diasLivres(long barbeiroId, String de, String ate, long servicoId, long... adicionais)
            throws Exception {
        return mvc.perform(comServicos(get("/barbeiros/{id}/dias-livres", barbeiroId)
                .param("de", de).param("ate", ate), servicoId, adicionais));
    }

    private static MockHttpServletRequestBuilder comServicos(MockHttpServletRequestBuilder pedido, long servicoId,
            long... adicionais) {
        pedido.param("servicoId", String.valueOf(servicoId));
        return adicionais.length == 0 ? pedido : pedido.param("adicionalIds",
                Arrays.stream(adicionais).mapToObj(String::valueOf).collect(Collectors.joining(",")));
    }

    private void inserirDireto(String inicio, String fim) {
        jdbc.update("""
                INSERT INTO agendamentos (cliente_id, barbeiro_id, servico_id, inicio, fim, preco)
                VALUES (1, 1, 1, ?::timestamp, ?::timestamp, 45.00)""", inicio, fim);
    }

    private void esperarUmPedidoTravar() {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class) == 0) {
            assertThat(System.nanoTime()).as("nenhum pedido ficou esperando o banco").isLessThan(limite);
            Thread.onSpinWait();
        }
    }
}
