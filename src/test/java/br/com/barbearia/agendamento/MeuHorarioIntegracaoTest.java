package br.com.barbearia.agendamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import br.com.barbearia.ComoAdministrador;
import br.com.barbearia.comum.LimiteDeTentativas;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** O relógio está parado em 14/01/2027, às 10:05 em São Paulo. É ignorado se o Docker estiver fechado. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ComoAdministrador.class)
@Testcontainers(disabledWithoutDocker = true)
@Sql(statements = """
        TRUNCATE agendamentos_adicionais, agendamentos, datas_fechadas, barbeiros_dias, barbeiros_servicos, clientes,
        barbeiros, servicos RESTART IDENTITY;
        INSERT INTO barbeiros (nome, inicio_expediente, fim_expediente) VALUES ('Carlos', '09:00', '18:00');
        INSERT INTO servicos (nome, duracao_minutos, preco, desenho)
        VALUES ('Corte', 30, 45.00, 'CORTE'), ('Barba', 20, 30.00, 'BARBA');
        INSERT INTO barbeiros_servicos (barbeiro_id, servico_id) VALUES (1, 1), (1, 2);
        INSERT INTO barbeiros_dias (barbeiro_id, dia) SELECT id, unnest(ARRAY ['SEGUNDA', 'TERCA', 'QUARTA', 'QUINTA',
        'SEXTA', 'SABADO', 'DOMINGO']) FROM barbeiros;""")
class MeuHorarioIntegracaoTest {

    private static final String MARIA = "21988887777";
    private static final String JOAO = "21999991234";
    private static final AtomicInteger ENDERECOS = new AtomicInteger();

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

    // Um por teste, para os erros de um não bloquearem o outro
    private String endereco = "203.0.113." + ENDERECOS.incrementAndGet();

    @Test
    void oClienteVeECancelaOProprioHorario() throws Exception {
        String codigo = agendar("Maria", MARIA, "2027-01-15T14:00", 2);

        // Do jeito que a pessoa digitar
        pedir("/meu-horario", codigo.toLowerCase().replace("-", " "), "(21) 98888-7777")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.servicoNome").value("Corte"))
                .andExpect(jsonPath("$.servicoDesenho").value("CORTE"))
                .andExpect(jsonPath("$.adicionais[*].nome", contains("Barba")))
                .andExpect(jsonPath("$.barbeiroNome").value("Carlos"))
                .andExpect(jsonPath("$.inicio").value("2027-01-15T14:00"))
                .andExpect(jsonPath("$.fim").value("2027-01-15T14:50"))
                .andExpect(jsonPath("$.preco").value(75.0))
                .andExpect(jsonPath("$.status").value("AGENDADO"))
                .andExpect(jsonPath("$.podeCancelar").value(true));

        pedir("/meu-horario/cancelar", codigo, MARIA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADO"))
                .andExpect(jsonPath("$.podeCancelar").value(false));
        pedir("/meu-horario/cancelar", codigo, MARIA)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("O agendamento já está cancelado."));
        pedir("/meu-horario", codigo, MARIA).andExpect(jsonPath("$.status").value("CANCELADO"));

        mvc.perform(get("/agendamentos").param("barbeiroId", "1").param("data", "2027-01-15"))
                .andExpect(jsonPath("$", empty()));
        agendar("João", JOAO, "2027-01-15T14:00");
    }

    @Test
    void qualquerErroDaAMesmaRespostaENaoCancelaNada() throws Exception {
        String daMaria = agendar("Maria", MARIA, "2027-01-15T14:00");
        String doJoao = agendar("João", JOAO, "2027-01-15T15:00");
        List<List<String>> erros = List.of(
                List.of(daMaria, JOAO), List.of(doJoao, MARIA), List.of("ZZZZZ-ZZZZZ", MARIA),
                List.of(daMaria, "21900000000"), List.of("ZZZZZ-ZZZZZ", "21900000000"));

        for (String caminho : List.of("/meu-horario", "/meu-horario/cancelar")) {
            endereco += "-" + caminho;
            List<String> respostas = erros.stream().map(erro -> corpo(caminho, erro.get(0), erro.get(1))).toList();

            assertThat(respostas).hasSize(5).containsOnly(respostas.getFirst());
            assertThat(respostas.getFirst())
                    .contains("404", "Nenhum horário com esse código e esse telefone. Confira os dois e tente de novo.")
                    .doesNotContain("Maria", "João", "Carlos", "2027");
        }
        assertThat(jdbc.queryForList("SELECT DISTINCT status FROM agendamentos", String.class))
                .containsExactly("AGENDADO");
    }

    @Test
    void aRespostaNaoTrazOsDadosDoClienteNemOId() throws Exception {
        String codigo = agendar("Maria", MARIA, "2027-01-15T14:00");

        assertThat(corpo("/meu-horario", codigo, MARIA)).contains("Carlos").doesNotContain("Maria", MARIA, codigo);
        pedir("/meu-horario", codigo, MARIA).andExpect(jsonPath("$.id").doesNotExist());
    }

    @Test
    void oCodigoSoApareceAoAgendarEOBancoGuardaSoOResumo() throws Exception {
        String codigo = agendar("Maria", MARIA, "2027-01-15T14:00");
        mvc.perform(post("/agendamentos").contentType(MediaType.APPLICATION_JSON).content("""
                {"clienteId": 1, "barbeiroId": 1, "servicoId": 1, "inicio": "2027-01-15T15:00"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").isString());

        for (String caminho : List.of("/agendamentos/1", "/agendamentos/recentes",
                "/agendamentos?barbeiroId=1&data=2027-01-15", "/agendamentos/agenda?de=2027-01-15&ate=2027-01-15")) {
            assertThat(mvc.perform(get(caminho)).andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString()).contains("Maria").doesNotContainIgnoringCase("codigo");
        }
        assertThat(jdbc.queryForObject("SELECT a::text FROM agendamentos a WHERE id = 1", String.class))
                .contains(Codigo.resumir(codigo)).doesNotContain(codigo, codigo.replace("-", ""));
    }

    @Test
    void limitaAsTentativasPorEndereco() throws Exception {
        String codigo = agendar("Maria", MARIA, "2027-01-15T14:00");
        for (int i = 0; i < LimiteDeTentativas.MAXIMO_DE_ERROS; i++) {
            pedir(i % 2 == 0 ? "/meu-horario" : "/meu-horario/cancelar", "ZZZZZ-ZZZZZ", MARIA)
                    .andExpect(status().isNotFound());
        }

        for (String caminho : List.of("/meu-horario", "/meu-horario/cancelar")) {
            pedir(caminho, codigo, MARIA)
                    .andExpect(status().isTooManyRequests())
                    .andExpect(header().string("Retry-After", "900"))
                    .andExpect(jsonPath("$.detail").value("Muitas tentativas. Espere 15 minutos e tente de novo."));
        }

        endereco += "-outro";
        pedir("/meu-horario", codigo, MARIA).andExpect(jsonPath("$.status").value("AGENDADO"));
    }

    @Test
    void naoCancelaOQueJaPassouNemAchaQuemAgendouAntesDeTerCodigo() throws Exception {
        jdbc.update("INSERT INTO clientes (nome, telefone) VALUES ('Maria', ?)", MARIA);
        jdbc.update("""
                INSERT INTO agendamentos (cliente_id, barbeiro_id, servico_id, inicio, fim, preco, codigo_resumo)
                VALUES (1, 1, 1, '2027-01-14 09:30', '2027-01-14 10:00', 45.00, ?),
                       (1, 1, 1, '2027-01-15 14:00', '2027-01-15 14:30', 45.00, NULL)""", Codigo.resumir("ABCDE-FGHJK"));

        pedir("/meu-horario", "ABCDE-FGHJK", MARIA)
                .andExpect(jsonPath("$.inicio").value("2027-01-14T09:30"))
                .andExpect(jsonPath("$.podeCancelar").value(false));
        pedir("/meu-horario/cancelar", "ABCDE-FGHJK", MARIA)
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail").value("Esse horário já passou e não pode mais ser cancelado."));
        pedir("/meu-horario", "null", MARIA).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @CsvSource({
            "' ', 21988887777, codigo, Informe o código",
            "ABCDE-FGHJK-ABCDE-FGHJK-ABCDE-F, 21988887777, codigo, O código tem 10 letras e números",
            "ABCDE-FGHJK, 98888, telefone, 'Use DDD + número, como (21) 99999-1234'"})
    void mostraOCampoInvalido(String codigo, String telefone, String campo, String mensagem) throws Exception {
        pedir("/meu-horario", codigo, telefone)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.length()").value(1))
                .andExpect(jsonPath("$.campos." + campo).value(mensagem));
    }

    /** Devolve o código que o cliente recebeu. */
    private String agendar(String nome, String telefone, String inicio, Integer... adicionais) throws Exception {
        String resposta = mvc.perform(post("/agendamentos/por-telefone").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"cliente": {"nome": "%s", "telefone": "%s"}, "barbeiroId": 1, "servicoId": 1,
                         "adicionalIds": %s, "inicio": "%s"}"""
                        .formatted(nome, telefone, List.of(adicionais), inicio)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(resposta, "$.codigo");
    }

    private ResultActions pedir(String caminho, String codigo, String telefone) throws Exception {
        return mvc.perform(post(caminho).contentType(MediaType.APPLICATION_JSON).content("""
                {"codigo": "%s", "telefone": "%s"}""".formatted(codigo, telefone))
                .with(pedido -> {
                    pedido.setRemoteAddr(endereco);
                    return pedido;
                }));
    }

    private String corpo(String caminho, String codigo, String telefone) {
        try {
            return pedir(caminho, codigo, telefone).andReturn().getResponse().getContentAsString();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
