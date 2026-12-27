package br.com.barbearia.aviso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import br.com.barbearia.ComoAdministrador;
import br.com.barbearia.aviso.ServidorFalso.Pedido;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** O caminho inteiro, do pedido até a chamada, com um CallMeBot falso. É ignorado se o Docker estiver fechado. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ComoAdministrador.class)
@Testcontainers(disabledWithoutDocker = true)
@ExtendWith(OutputCaptureExtension.class)
@Sql(statements = """
        TRUNCATE agendamentos_adicionais, agendamentos, barbeiros_servicos, clientes, barbeiros, servicos
        RESTART IDENTITY;
        INSERT INTO barbeiros (nome, inicio_expediente, fim_expediente) VALUES ('Carlos', '09:00', '18:00');
        INSERT INTO servicos (nome, duracao_minutos, preco) VALUES ('Corte', 30, 45.00), ('Barba', 20, 30.00);
        INSERT INTO barbeiros_servicos (barbeiro_id, servico_id) VALUES (1, 1), (1, 2);""")
class AvisoIntegracaoTest {

    private static final ServidorFalso CALLMEBOT = new ServidorFalso();

    @Container
    @ServiceConnection
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17");

    @DynamicPropertySource
    static void ligarOAviso(DynamicPropertyRegistry propriedades) {
        propriedades.add("barbearia.avisos.canal", () -> "whatsapp");
        propriedades.add("barbearia.avisos.tempo-limite", () -> "2s");
        propriedades.add("barbearia.avisos.whatsapp.endereco", () -> CALLMEBOT.endereco() + "/whatsapp.php");
        propriedades.add("barbearia.avisos.whatsapp.telefone", () -> "+5521977776666");
        propriedades.add("barbearia.avisos.whatsapp.chave", () -> "chave-inventada");
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transacao;

    @Autowired
    private ApplicationEventPublisher eventos;

    @BeforeEach
    void responderBem() {
        CALLMEBOT.responder(200, "Message queued.");
    }

    @Test
    void avisaAoAgendarEAoCancelarSemDadosDoCliente() throws Exception {
        agendar("2030-01-15T14:00").andExpect(status().isCreated());
        assertThat(proximoTexto())
                .isEqualTo("Novo agendamento\nServiço: Corte\nBarbeiro: Carlos\nData: 15/01/2030 às 14:00");

        mvc.perform(patch("/agendamentos/1/cancelar")).andExpect(status().isOk());
        assertThat(proximoTexto())
                .isEqualTo("Agendamento cancelado\nServiço: Corte\nBarbeiro: Carlos\nData: 15/01/2030 às 14:00");
    }

    @Test
    void avisaOsAdicionaisEOCancelamentoFeitoPeloClienteSemMostrarOCodigo() throws Exception {
        String resposta = agendar("2030-01-15T14:00", "2").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String codigo = JsonPath.read(resposta, "$.codigo");
        assertThat(proximoTexto()).doesNotContain(codigo)
                .isEqualTo("Novo agendamento\nServiço: Corte + Barba\nBarbeiro: Carlos\nData: 15/01/2030 às 14:00");

        mvc.perform(post("/meu-horario/cancelar").contentType(MediaType.APPLICATION_JSON).content("""
                {"codigo": "%s", "telefone": "21988887777"}""".formatted(codigo))).andExpect(status().isOk());
        assertThat(proximoTexto()).doesNotContain(codigo)
                .isEqualTo("Agendamento cancelado\nServiço: Corte + Barba\nBarbeiro: Carlos\nData: 15/01/2030 às 14:00");
    }

    @Test
    void soAvisaDepoisDeSalvar() throws Exception {
        AtomicInteger salvos = new AtomicInteger();
        CALLMEBOT.antesDeResponder(() -> salvos.set(contarAgendamentos()));

        agendar("2030-01-15T14:00").andExpect(status().isCreated());

        proximoTexto();
        assertThat(salvos).hasValue(1);
    }

    @Test
    void naoAvisaOQueFoiRecusadoOuDesfeito() throws Exception {
        agendar("2030-01-15T14:00").andExpect(status().isCreated());
        proximoTexto();

        agendar("2030-01-15T14:15").andExpect(status().isConflict());
        agendar("2030-01-15T20:00").andExpect(status().is(422));
        mvc.perform(patch("/agendamentos/99/cancelar")).andExpect(status().isNotFound());
        transacao.executeWithoutResult(situacao -> {
            eventos.publishEvent(new Aviso(TipoAviso.AGENDADO, "Corte", "Carlos", LocalDateTime.now()));
            situacao.setRollbackOnly();
        });

        assertThat(CALLMEBOT.pedidos.poll(500, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void aRespostaNaoEsperaOAviso() throws Exception {
        CountDownLatch travado = new CountDownLatch(1);
        CALLMEBOT.antesDeResponder(() -> {
            try {
                travado.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        });

        // O CallMeBot só responde depois do countDown. Se a resposta esperasse por ele, o aviso já estaria na lista.
        agendar("2030-01-15T14:00").andExpect(status().isCreated());
        assertThat(CALLMEBOT.pedidos).isEmpty();

        travado.countDown();
        assertThat(proximoTexto()).startsWith("Novo agendamento");
    }

    @Test
    void seOAvisoFalharOAgendamentoValeEOLogNaoMostraNadaPrivado(CapturedOutput saida) throws Exception {
        CALLMEBOT.responder(203, "APIKey chave-inventada is invalid for +5521977776666");

        agendar("2030-01-15T14:00").andExpect(status().isCreated());
        proximoTexto();
        esperarNoLog(saida, "Aviso não enviado");

        assertThat(contarAgendamentos()).isEqualTo(1);
        assertThat(saida.getAll()).contains("HTTP 203")
                .doesNotContain("chave-inventada", "977776666", "whatsapp.php", "apikey=", "Maria", "988887777");
    }

    private ResultActions agendar(String inicio) throws Exception {
        return agendar(inicio, "");
    }

    private ResultActions agendar(String inicio, String adicionais) throws Exception {
        return mvc.perform(post("/agendamentos/por-telefone").contentType(MediaType.APPLICATION_JSON).content("""
                {"cliente": {"nome": "Maria", "telefone": "21988887777"}, "barbeiroId": 1, "servicoId": 1,
                 "adicionalIds": [%s], "inicio": "%s"}""".formatted(adicionais, inicio)));
    }

    /** Confere também que nenhum campo da chamada leva o nome ou o telefone do cliente. */
    private String proximoTexto() throws InterruptedException {
        Pedido pedido = CALLMEBOT.pedidos.poll(10, TimeUnit.SECONDS);
        assertThat(pedido).as("nenhum aviso chegou").isNotNull();
        assertThat(pedido.toString()).doesNotContain("Maria", "988887777");
        return pedido.campos().get("text");
    }

    private int contarAgendamentos() {
        return jdbc.queryForObject("SELECT count(*) FROM agendamentos", Integer.class);
    }

    private static void esperarNoLog(CapturedOutput saida, String texto) throws InterruptedException {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!saida.getAll().contains(texto)) {
            assertThat(System.nanoTime()).as("não apareceu no log: " + texto).isLessThan(limite);
            Thread.sleep(20);
        }
    }
}
