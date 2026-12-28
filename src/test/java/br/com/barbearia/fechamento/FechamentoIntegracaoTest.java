package br.com.barbearia.fechamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import br.com.barbearia.ComoAdministrador;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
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
 * Os dias da semana de cada barbeiro e as datas fechadas. É ignorado se o Docker estiver fechado.
 * O relógio está parado na quinta-feira, 14/01/2027, às 10:05 em São Paulo. Carlos trabalha de segunda a sábado e
 * Pedro, só na sexta e no domingo.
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
        INSERT INTO servicos (nome, duracao_minutos, preco, desenho)
        VALUES ('Corte', 30, 45.00, 'CORTE'), ('Barba', 20, 30.00, 'BARBA'), ('Combo', 60, 70.00, 'CORTE_E_BARBA');
        INSERT INTO barbeiros_servicos (barbeiro_id, servico_id) VALUES (1, 1), (1, 2), (1, 3), (2, 1);
        INSERT INTO barbeiros_dias (barbeiro_id, dia)
        VALUES (1, 'SEGUNDA'), (1, 'TERCA'), (1, 'QUARTA'), (1, 'QUINTA'), (1, 'SEXTA'), (1, 'SABADO'),
               (2, 'SEXTA'), (2, 'DOMINGO');""")
class FechamentoIntegracaoTest {

    private static final long CARLOS = 1;
    private static final long PEDRO = 2;
    private static final String SEXTA = "2027-01-15";
    private static final String SABADO = "2027-01-16";
    private static final String DOMINGO = "2027-01-17";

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

    @Autowired
    private DataFechadaService service;

    // ---------- Dias da semana ----------

    @Test
    void oDiaDeFolgaDaSemanaNaoApareceLivreENaoAceitaAgendamento() throws Exception {
        horariosLivres(CARLOS, DOMINGO).andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
        horariosLivres(PEDRO, DOMINGO).andExpect(jsonPath("$.length()").value(7));
        dias("dias-livres", CARLOS).andExpect(jsonPath("$", contains("2027-01-14", SEXTA, SABADO, "2027-01-18")));
        dias("dias-fechados", CARLOS).andExpect(jsonPath("$", contains(DOMINGO)));
        dias("dias-livres", PEDRO).andExpect(jsonPath("$", contains(SEXTA, DOMINGO)));
        dias("dias-fechados", PEDRO).andExpect(jsonPath("$", contains("2027-01-14", SABADO, "2027-01-18")));

        recusarPorEstarFechado(CARLOS, DOMINGO, "Carlos");
        recusarPorEstarFechado(PEDRO, SABADO, "Pedro");
        agendar(PEDRO, DOMINGO).andExpect(status().isCreated());
        agendar(CARLOS, SABADO).andExpect(status().isCreated());
    }

    // ---------- Datas fechadas ----------

    @Test
    void aDataDaBarbeariaFechaParaTodosEVoltaAoReabrir() throws Exception {
        fechar(SEXTA, null, "Feriado").andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.data").value(SEXTA))
                .andExpect(jsonPath("$.motivo").value("Feriado"))
                .andExpect(jsonPath("$.barbeiroId").value(nullValue()))
                .andExpect(jsonPath("$.barbeiroNome").value(nullValue()));

        for (long barbeiro : new long[] {CARLOS, PEDRO}) {
            horariosLivres(barbeiro, SEXTA).andExpect(jsonPath("$", empty()));
            dias("dias-livres", barbeiro).andExpect(content().string(not(containsString(SEXTA))));
            dias("dias-fechados", barbeiro).andExpect(content().string(containsString(SEXTA)));
        }
        recusarPorEstarFechado(CARLOS, SEXTA, "Carlos");
        recusarPorEstarFechado(PEDRO, SEXTA, "Pedro");

        mvc.perform(delete("/datas-fechadas/1")).andExpect(status().isNoContent());

        dias("dias-fechados", CARLOS).andExpect(jsonPath("$", contains(DOMINGO)));
        horariosLivres(PEDRO, SEXTA).andExpect(jsonPath("$.length()").value(7));
        agendar(CARLOS, SEXTA).andExpect(status().isCreated());
        mvc.perform(delete("/datas-fechadas/1")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Data fechada 1 não encontrada."));
    }

    @Test
    void aFolgaFechaSoParaOBarbeiroDela() throws Exception {
        fechar(SEXTA, PEDRO, " ").andExpect(status().isCreated())
                .andExpect(jsonPath("$.barbeiroId").value(2))
                .andExpect(jsonPath("$.barbeiroNome").value("Pedro"))
                .andExpect(jsonPath("$.motivo").value(nullValue()));

        horariosLivres(PEDRO, SEXTA).andExpect(jsonPath("$", empty()));
        recusarPorEstarFechado(PEDRO, SEXTA, "Pedro");
        dias("dias-fechados", CARLOS).andExpect(jsonPath("$", contains(DOMINGO)));
        agendar(CARLOS, SEXTA).andExpect(status().isCreated());
    }

    @Test
    void listaAsProximasEmOrdemComADaBarbeariaPrimeiro() throws Exception {
        jdbc.update("INSERT INTO datas_fechadas (data, motivo) VALUES ('2027-01-13', 'Já passou')");
        fechar("2027-12-25", null, "Natal").andExpect(status().isCreated());
        fechar(SEXTA, PEDRO, null).andExpect(status().isCreated());
        fechar(SEXTA, CARLOS, null).andExpect(status().isCreated());
        fechar(SEXTA, null, null).andExpect(status().isCreated());
        fechar("2027-01-14", null, "Hoje").andExpect(status().isCreated());

        mvc.perform(get("/datas-fechadas"))
                .andExpect(jsonPath("$[*].data", contains("2027-01-14", SEXTA, SEXTA, SEXTA, "2027-12-25")))
                .andExpect(jsonPath("$[*].barbeiroNome", contains(null, null, "Carlos", "Pedro", null)));
    }

    @Test
    void recusaDataRepetidaPassadaOuInvalida() throws Exception {
        fechar(SEXTA, null, "Feriado").andExpect(status().isCreated());
        fechar(SEXTA, PEDRO, null).andExpect(status().isCreated());

        fechar(SEXTA, null, "De novo").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Essa data já está fechada para a barbearia toda."));
        fechar(SEXTA, PEDRO, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Essa data já está fechada para Pedro."));
        fechar("2027-01-13", null, null).andExpect(status().is(422))
                .andExpect(jsonPath("$.detail").value("Essa data já passou."));
        fechar(SABADO, 99L, null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Barbeiro 99 não encontrado."));
        fechar("2027-02-30", null, null).andExpect(status().isBadRequest());
        fechar(SABADO, null, "a".repeat(101)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.motivo").value("Use no máximo 100 caracteres"));
        enviar(post("/datas-fechadas"), "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.data").value("Informe a data"));

        mvc.perform(get("/datas-fechadas")).andExpect(jsonPath("$.length()").value(2));
    }

    /** O motivo pode ser particular, como uma consulta. Quem agenda só fica sabendo que o dia está fechado. */
    @Test
    void oMotivoNaoApareceParaQuemAgenda() throws Exception {
        fechar(SEXTA, CARLOS, "Consulta do Carlos").andExpect(status().isCreated());

        for (ResultActions resposta : new ResultActions[] {dias("dias-fechados", CARLOS), dias("dias-livres", CARLOS),
                horariosLivres(CARLOS, SEXTA), agendar(CARLOS, SEXTA), mvc.perform(get("/barbeiros"))}) {
            resposta.andExpect(content().string(not(containsString("Consulta"))));
        }
    }

    @Test
    void osDiasFechadosSeguemOsLimitesDosDiasLivres() throws Exception {
        MockHttpServletRequestBuilder demais = get("/barbeiros/1/dias-fechados").param("de", SEXTA).param("ate", "2027-02-15");
        mvc.perform(demais).andExpect(status().is(422));
        mvc.perform(get("/barbeiros/1/dias-fechados").param("de", SEXTA).param("ate", "2027-01-14"))
                .andExpect(status().is(422));
        mvc.perform(get("/barbeiros/99/dias-fechados").param("de", SEXTA).param("ate", SEXTA))
                .andExpect(status().isNotFound());
        mvc.perform(get("/barbeiros/1/dias-fechados")).andExpect(status().isBadRequest());
    }

    // ---------- Quem já estava marcado ----------

    @Test
    void fecharNaoCancelaNadaEMostraQuemEstaMarcado() throws Exception {
        String codigo = JsonPath.read(agendar(CARLOS, SEXTA).andReturn().getResponse().getContentAsString(), "$.codigo");
        agendar(PEDRO, SEXTA).andExpect(status().isCreated());
        agendar(CARLOS, SABADO).andExpect(status().isCreated());
        jdbc.update("""
                INSERT INTO agendamentos (cliente_id, barbeiro_id, servico_id, inicio, fim, preco, status)
                VALUES (1, 1, 1, '2027-01-15 12:00', '2027-01-15 12:30', 45.00, 'CANCELADO'),
                       (1, 1, 1, '2027-01-14 09:00', '2027-01-14 09:30', 45.00, 'AGENDADO')""");
        emDiasFechados().andExpect(status().isOk()).andExpect(jsonPath("$", empty()));

        fechar(SEXTA, CARLOS, null).andExpect(status().isCreated());
        emDiasFechados().andExpect(jsonPath("$[*].id", contains(1)))
                .andExpect(jsonPath("$[0].clienteNome").value("João"))
                .andExpect(jsonPath("$[0].clienteTelefone").value("21999991234"))
                .andExpect(jsonPath("$[0].barbeiroNome").value("Carlos"))
                .andExpect(jsonPath("$[0].inicio").value("2027-01-15T10:00"))
                .andExpect(jsonPath("$[0].status").value("AGENDADO"));

        fechar(SEXTA, null, "Feriado").andExpect(status().isCreated());
        // O de hoje, às 9h, já começou, e o cancelado não precisa de mais nada
        fechar("2027-01-14", null, null).andExpect(status().isCreated());
        emDiasFechados().andExpect(jsonPath("$[*].id", containsInAnyOrder(1, 2)));

        // Continua valendo: o cliente ainda vê, e só quem quiser cancela
        String dados = """
                {"codigo": "%s", "telefone": "21999991234"}""".formatted(codigo);
        enviar(post("/meu-horario"), dados).andExpect(jsonPath("$.status").value("AGENDADO"))
                .andExpect(jsonPath("$.podeCancelar").value(true));
        mvc.perform(patch("/agendamentos/2/cancelar")).andExpect(status().isOk());
        emDiasFechados().andExpect(jsonPath("$[*].id", contains(1)));

        mvc.perform(delete("/datas-fechadas/1")).andExpect(status().isNoContent());
        mvc.perform(delete("/datas-fechadas/2")).andExpect(status().isNoContent());
        emDiasFechados().andExpect(jsonPath("$", empty()));
    }

    @Test
    void tirarUmDiaDaSemanaTambemMostraQuemEstaMarcado() throws Exception {
        agendar(CARLOS, SABADO).andExpect(status().isCreated());
        agendar(CARLOS, SEXTA).andExpect(status().isCreated());

        trocarDiasDoCarlos("\"SEGUNDA\", \"SEXTA\"").andExpect(status().isOk());

        emDiasFechados().andExpect(jsonPath("$[*].inicio", contains("2027-01-16T10:00")));
        dias("dias-fechados", CARLOS).andExpect(jsonPath("$", contains("2027-01-14", SABADO, DOMINGO)));
        recusarPorEstarFechado(CARLOS, SABADO, "Carlos");
    }

    // ---------- Pedidos ao mesmo tempo ----------

    /** Quem agenda enquanto o dia fecha espera um instante e é recusado, em vez de entrar no dia já fechado. */
    @ParameterizedTest(name = "fecha para {0}")
    @CsvSource(value = {"a barbearia toda, ", "Carlos, 1"})
    void quemAgendaEnquantoODiaFechaERecusado(String quem, Long barbeiroId) {
        CompletableFuture<Integer> pedido = transacao.execute(status -> {
            service.fechar(new DataFechadaRequest(LocalDate.parse(SEXTA), barbeiroId, null));
            CompletableFuture<Integer> emEspera = CompletableFuture.supplyAsync(() -> statusDe(() -> agendar(CARLOS, SEXTA)));
            esperarUmPedidoTravar();
            return emEspera;
        });

        assertThat(pedido).succeedsWithin(10, TimeUnit.SECONDS).isEqualTo(422);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM agendamentos", Integer.class)).isZero();
    }

    /** Ao contrário: quem chegou antes fica marcado, e a lista já mostra o horário assim que o dia fecha. */
    @Test
    void fecharEsperaQuemJaEstavaAgendando() throws Exception {
        CompletableFuture<Integer> fechamento = transacao.execute(status -> {
            assertThat(statusDe(() -> agendar(CARLOS, SEXTA))).isEqualTo(201);
            CompletableFuture<Integer> emEspera =
                    CompletableFuture.supplyAsync(() -> statusDe(() -> fechar(SEXTA, null, null)));
            esperarUmPedidoTravar();
            return emEspera;
        });

        assertThat(fechamento).succeedsWithin(10, TimeUnit.SECONDS).isEqualTo(201);
        emDiasFechados().andExpect(jsonPath("$[*].id", contains(1)));
    }

    // ---------- Combinações que já existiam ----------

    /** Antes da regra, dava para marcar o Combo com um Corte. Esses continuam abrindo em todo lugar. */
    @Test
    void oAgendamentoAntigoComServicoRepetidoContinuaAbrindo() throws Exception {
        String codigo = JsonPath.read(agendar(CARLOS, SEXTA).andReturn().getResponse().getContentAsString(), "$.codigo");
        jdbc.update("INSERT INTO agendamentos_adicionais (agendamento_id, servico_id) VALUES (1, 3), (1, 2)");

        mvc.perform(get("/agendamentos/1")).andExpect(jsonPath("$.adicionais[*].nome", contains("Barba", "Combo")));
        mvc.perform(get("/agendamentos/recentes"))
                .andExpect(jsonPath("$[0].adicionais[*].nome", contains("Barba", "Combo")));
        mvc.perform(get("/agendamentos/agenda").param("de", SEXTA).param("ate", SEXTA))
                .andExpect(jsonPath("$.agendamentos[0].adicionais[*].nome", contains("Barba", "Combo")));
        enviar(post("/meu-horario"), """
                {"codigo": "%s", "telefone": "21999991234"}""".formatted(codigo))
                .andExpect(jsonPath("$.adicionais[*].nome", contains("Barba", "Combo")));

        enviar(post("/agendamentos/por-telefone"), """
                {"cliente": {"nome": "Maria", "telefone": "21988887777"}, "barbeiroId": 1, "servicoId": 1,
                 "adicionalIds": [3], "inicio": "2027-01-15T14:00"}""")
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail").value("Combo já inclui Corte. Escolha só um dos dois."));
        mvc.perform(patch("/agendamentos/1/cancelar")).andExpect(status().isOk());
    }

    /** Às 10h. */
    private ResultActions agendar(long barbeiroId, String dia) throws Exception {
        return enviar(post("/agendamentos"), """
                {"clienteId": 1, "barbeiroId": %d, "servicoId": 1, "inicio": "%sT10:00"}""".formatted(barbeiroId, dia));
    }

    private void recusarPorEstarFechado(long barbeiroId, String dia, String nome) throws Exception {
        String recusa = "Esse dia está fechado para %s. Escolha outra data.".formatted(nome);
        agendar(barbeiroId, dia).andExpect(status().is(422)).andExpect(jsonPath("$.detail").value(recusa));
        enviar(post("/agendamentos/por-telefone"), """
                {"cliente": {"nome": "Maria", "telefone": "21988887777"}, "barbeiroId": %d, "servicoId": 1,
                 "inicio": "%sT10:00"}""".formatted(barbeiroId, dia))
                .andExpect(status().is(422)).andExpect(jsonPath("$.detail").value(recusa));
    }

    private ResultActions fechar(String data, Long barbeiroId, String motivo) throws Exception {
        return enviar(post("/datas-fechadas"), """
                {"data": "%s", "barbeiroId": %s, "motivo": %s}"""
                .formatted(data, barbeiroId, motivo == null ? null : '"' + motivo + '"'));
    }

    private ResultActions trocarDiasDoCarlos(String dias) throws Exception {
        return enviar(put("/barbeiros/1"), """
                {"nome": "Carlos", "inicioExpediente": "09:00", "fimExpediente": "18:00", "dias": [%s],
                 "servicoIds": [1]}""".formatted(dias));
    }

    private ResultActions emDiasFechados() throws Exception {
        return mvc.perform(get("/agendamentos/em-dias-fechados"));
    }

    private ResultActions horariosLivres(long barbeiroId, String data) throws Exception {
        return mvc.perform(get("/barbeiros/{id}/horarios-livres", barbeiroId).param("data", data).param("servicoId", "1"));
    }

    /** De hoje, quinta-feira, até segunda. */
    private ResultActions dias(String quais, long barbeiroId) throws Exception {
        return mvc.perform(get("/barbeiros/{id}/" + quais, barbeiroId)
                .param("de", "2027-01-14").param("ate", "2027-01-18").param("servicoId", "1"));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder pedido, String json) throws Exception {
        return mvc.perform(pedido.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private interface Pedido {
        ResultActions fazer() throws Exception;
    }

    private static int statusDe(Pedido pedido) {
        try {
            return pedido.fazer().andReturn().getResponse().getStatus();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void esperarUmPedidoTravar() {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class) == 0) {
            assertThat(System.nanoTime()).as("nenhum pedido ficou esperando o banco").isLessThan(limite);
            Thread.onSpinWait();
        }
    }
}
