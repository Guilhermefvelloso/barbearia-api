package br.com.barbearia.agendamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Sobe a API com um PostgreSQL descartável. É ignorado se o Docker estiver fechado.
 * O relógio está parado em 14/01/2027, às 10:05 em São Paulo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@Sql(statements = """
        TRUNCATE agendamentos, clientes, barbeiros, servicos RESTART IDENTITY;
        INSERT INTO clientes (nome, telefone) VALUES ('João', '21999991234');
        INSERT INTO barbeiros (nome, inicio_expediente, fim_expediente)
        VALUES ('Carlos', '09:00', '18:00'), ('Pedro', '09:00', '11:00');
        INSERT INTO servicos (nome, duracao_minutos, preco)
        VALUES ('Corte', 30, 45.00), ('Sobrancelha', 10, 15.00), ('Corte e barba', 60, 80.00);""")
class AgendamentoIntegracaoTest {

    private static final long CARLOS = 1;
    private static final long PEDRO = 2;
    private static final long CORTE = 1;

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
                {"nome": "Corte", "duracaoMinutos": 50, "preco": 60.00}""")).andExpect(status().isOk());

        mvc.perform(get("/agendamentos/1"))
                .andExpect(jsonPath("$.preco").value(45.0))
                .andExpect(jsonPath("$.fim").value("2027-01-15T14:30"));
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

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "no começo,     1, 2027-01-15T13:45",
            "no meio,       2, 2027-01-15T14:10",
            "no fim,        1, 2027-01-15T14:15",
            "mesmo horário, 1, 2027-01-15T14:00",
            "em volta,      3, 2027-01-15T13:45"})
    void recusaHorarioSobreposto(String caso, long servicoId, String inicio) throws Exception {
        agendar(CARLOS, CORTE, "2027-01-15T14:00").andExpect(status().isCreated());

        agendar(CARLOS, servicoId, inicio)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("O barbeiro já tem um agendamento nesse horário."));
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
            "antes de abrir,     2027-01-15T08:45",
            "termina após fechar, 2027-01-15T17:45"})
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
    void naoExcluiClienteComAgendamentos() throws Exception {
        agendar(CARLOS, CORTE, "2027-01-15T14:00").andExpect(status().isCreated());

        mvc.perform(delete("/clientes/1")).andExpect(status().isConflict());
        mvc.perform(get("/clientes/1")).andExpect(status().isOk());
    }

    @Test
    void mostraOsHorariosLivresComAAgendaVaziaParcialECheia() throws Exception {
        horariosLivresDoPedro().andExpect(jsonPath("$[*].inicio", contains("2027-01-15T09:00", "2027-01-15T09:15",
                "2027-01-15T09:30", "2027-01-15T09:45", "2027-01-15T10:00", "2027-01-15T10:15", "2027-01-15T10:30")));

        agendar(PEDRO, CORTE, "2027-01-15T09:45").andExpect(status().isCreated());
        horariosLivresDoPedro()
                .andExpect(jsonPath("$[*].inicio", contains("2027-01-15T09:00", "2027-01-15T09:15",
                        "2027-01-15T10:15", "2027-01-15T10:30")))
                .andExpect(jsonPath("$[0].fim").value("2027-01-15T09:30"));

        agendar(PEDRO, CORTE, "2027-01-15T09:15").andExpect(status().isCreated());
        agendar(PEDRO, CORTE, "2027-01-15T10:15").andExpect(status().isCreated());
        horariosLivresDoPedro().andExpect(status().isOk()).andExpect(jsonPath("$", empty()));

        cancelar(1).andExpect(status().isOk());
        horariosLivresDoPedro().andExpect(jsonPath("$[*].inicio", contains("2027-01-15T09:45")));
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
            inserirDireto("2027-01-15 14:00", "2027-01-15 14:30");
            CompletableFuture<Integer> emEspera = CompletableFuture.supplyAsync(() -> statusAoAgendar("2027-01-15T14:15"));
            esperarUmPedidoTravar();
            return emEspera;
        });

        assertThat(pedido).succeedsWithin(10, TimeUnit.SECONDS).isEqualTo(409);
    }

    /** Cada um espera o outro terminar. O pedido espera há mais tempo, então é ele que o PostgreSQL desfaz. */
    @Test
    void respondeConflitoQuandoOBancoDesfazUmDeadlock() {
        CompletableFuture<Integer> pedido = transacao.execute(status -> {
            jdbc.execute("SET LOCAL deadlock_timeout = '1min'");
            inserirDireto("2027-01-15 14:00", "2027-01-15 14:30");
            CompletableFuture<Integer> emEspera = CompletableFuture.supplyAsync(() -> statusAoAgendar("2027-01-15T14:15"));
            esperarUmPedidoTravar();
            inserirDireto("2027-01-15 14:30", "2027-01-15 15:00");
            return emEspera;
        });

        assertThat(pedido).succeedsWithin(10, TimeUnit.SECONDS).isEqualTo(409);
    }

    private ResultActions agendar(long barbeiroId, long servicoId, String inicio) throws Exception {
        return mvc.perform(post("/agendamentos").contentType(MediaType.APPLICATION_JSON).content("""
                {"clienteId": 1, "barbeiroId": %d, "servicoId": %d, "inicio": "%s"}"""
                .formatted(barbeiroId, servicoId, inicio)));
    }

    private int statusAoAgendar(String inicio) {
        try {
            return agendar(CARLOS, CORTE, inicio).andReturn().getResponse().getStatus();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private ResultActions cancelar(long id) throws Exception {
        return mvc.perform(patch("/agendamentos/{id}/cancelar", id));
    }

    private ResultActions agendaDoCarlos() throws Exception {
        return mvc.perform(get("/agendamentos").param("barbeiroId", "1").param("data", "2027-01-15"));
    }

    private ResultActions horariosLivresDoPedro() throws Exception {
        return mvc.perform(get("/barbeiros/2/horarios-livres").param("data", "2027-01-15").param("servicoId", "1"));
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
