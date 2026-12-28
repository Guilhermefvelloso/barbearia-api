package br.com.barbearia.aviso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import br.com.barbearia.ComoAdministrador;
import br.com.barbearia.aviso.ServidorFalso.Pedido;
import br.com.barbearia.cliente.Cliente;
import br.com.barbearia.cliente.ClienteRepository;
import com.jayway.jsonpath.JsonPath;
import com.zaxxer.hikari.HikariDataSource;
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
import org.springframework.dao.DataIntegrityViolationException;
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
        TRUNCATE agendamentos_adicionais, agendamentos, datas_fechadas, barbeiros_dias, barbeiros_servicos, clientes,
        barbeiros, servicos RESTART IDENTITY;
        INSERT INTO barbeiros (nome, inicio_expediente, fim_expediente) VALUES ('Carlos', '09:00', '18:00');
        INSERT INTO servicos (nome, duracao_minutos, preco) VALUES ('Corte', 30, 45.00), ('Barba', 20, 30.00);
        INSERT INTO servicos (nome, duracao_minutos, preco, desenho)
        VALUES ('Corte e barba', 45, 70.00, 'CORTE_E_BARBA'), ('Sobrancelha', 10, 15.00, 'SOBRANCELHA');
        INSERT INTO barbeiros_servicos (barbeiro_id, servico_id) SELECT 1, id FROM servicos;
        INSERT INTO barbeiros_dias (barbeiro_id, dia) SELECT id, unnest(ARRAY ['SEGUNDA', 'TERCA', 'QUARTA', 'QUINTA',
        'SEXTA', 'SABADO', 'DOMINGO']) FROM barbeiros;""")
class AvisoIntegracaoTest {

    private static final ServidorFalso CALLMEBOT = new ServidorFalso();

    private static final String DA_MARIA = """
            Cliente: Maria
            Telefone: (21) 98888-7777
            Serviço: Corte
            Barbeiro: Carlos
            Data: 15/01/2030 às 14:00
            Conversar: https://wa.me/5521988887777""";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17");

    @DynamicPropertySource
    static void ligarOAviso(DynamicPropertyRegistry propriedades) {
        propriedades.add("barbearia.avisos.canal", () -> "whatsapp");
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

    @Autowired
    private HikariDataSource conexoes;

    @Autowired
    private ClienteRepository clientes;

    @BeforeEach
    void responderBem() {
        CALLMEBOT.responder(200, "Message queued.");
    }

    @Test
    void avisaAoAgendarEAoCancelarComONomeEOTelefone() throws Exception {
        agendar("2030-01-15T14:00").andExpect(status().isCreated());
        assertThat(proximoTexto()).isEqualTo("Novo agendamento\n" + DA_MARIA);

        mvc.perform(patch("/agendamentos/1/cancelar")).andExpect(status().isOk());
        assertThat(proximoTexto()).isEqualTo("Agendamento cancelado\n" + DA_MARIA);
    }

    /** O cadastro e as respostas da API continuam com o nome de antes, porque qualquer um digita o telefone de outro. */
    @Test
    void usaONomeDigitadoNoAgendamentoMesmoQueOTelefoneTenhaCadastro() throws Exception {
        jdbc.update("INSERT INTO clientes (nome, telefone) VALUES ('Dona Maria', '21988887777')");

        agendar("2030-01-15T14:00").andExpect(status().isCreated())
                .andExpect(content().string(not(containsString("Maria"))));
        assertThat(proximoTexto()).isEqualTo("Novo agendamento\n" + DA_MARIA);
        mvc.perform(patch("/agendamentos/1/cancelar")).andExpect(status().isOk())
                .andExpect(jsonPath("$.clienteNome").value("Dona Maria"));
        assertThat(proximoTexto()).isEqualTo("Agendamento cancelado\n" + DA_MARIA);
        assertThat(jdbc.queryForList("SELECT nome FROM clientes", String.class)).containsExactly("Dona Maria");

        // Marcado antes de o nome digitado ser guardado, ou por quem escolheu o cliente no cadastro
        mvc.perform(post("/agendamentos").contentType(MediaType.APPLICATION_JSON).content("""
                {"clienteId": 1, "barbeiroId": 1, "servicoId": 1, "inicio": "2030-01-15T15:00"}"""))
                .andExpect(status().isCreated());
        assertThat(proximoTexto()).contains("\nCliente: Dona Maria\n");
    }

    @Test
    void avisaOsAdicionaisEOCancelamentoFeitoPeloClienteSemMostrarOCodigo() throws Exception {
        String resposta = agendar("2030-01-15T14:00", "2").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String codigo = JsonPath.read(resposta, "$.codigo");
        assertThat(proximoTexto()).doesNotContain(codigo)
                .startsWith("Novo agendamento\nCliente: Maria\n")
                .contains("\nServiço: Corte\nAdicionais: Barba\nBarbeiro: Carlos\n");

        mvc.perform(post("/meu-horario/cancelar").contentType(MediaType.APPLICATION_JSON).content("""
                {"codigo": "%s", "telefone": "21988887777"}""".formatted(codigo))).andExpect(status().isOk());
        assertThat(proximoTexto()).doesNotContain(codigo)
                .startsWith("Agendamento cancelado\nCliente: Maria\nTelefone: (21) 98888-7777\n")
                .contains("\nServiço: Corte\nAdicionais: Barba\nBarbeiro: Carlos\n");
    }

    @Test
    void avisaOComboCompletoComOServicoCadastradoEASobrancelha() throws Exception {
        mvc.perform(post("/agendamentos/por-telefone").contentType(MediaType.APPLICATION_JSON).content("""
                {"cliente": {"nome": "Maria", "telefone": "21988887777"}, "barbeiroId": 1, "servicoId": 3,
                 "adicionalIds": [4], "inicio": "2030-01-15T14:00"}""")).andExpect(status().isCreated());

        assertThat(proximoTexto()).contains("\nServiço: Corte e barba\nAdicionais: Sobrancelha\nBarbeiro: Carlos\n");
    }

    /** O PostgreSQL explica a recusa com o valor repetido, e o Hibernate copia a explicação para os logs. */
    @Test
    void oErroDoBancoNaoLevaONomeNemOTelefoneAosLogs(CapturedOutput saida) {
        jdbc.update("INSERT INTO clientes (nome, telefone) VALUES ('Maria', '21988887777')");

        assertThatThrownBy(() -> clientes.saveAndFlush(new Cliente("Maria", "21988887777")))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageNotContaining("98888");
        assertThat(saida.getAll()).contains("duplicate key").doesNotContain("Maria", "988887777");
    }

    /** A instância abre poucas conexões. Uma presa até o CallMeBot responder faria falta aos outros pedidos. */
    @Test
    void soAvisaDepoisDeSalvarEDeDevolverAConexaoDoBanco() throws Exception {
        AtomicInteger emUso = new AtomicInteger(-1);
        AtomicInteger salvos = new AtomicInteger();
        CALLMEBOT.antesDeResponder(() -> {
            emUso.set(conexoes.getHikariPoolMXBean().getActiveConnections());
            salvos.set(contarAgendamentos());
        });

        agendar("2030-01-15T14:00").andExpect(status().isCreated());

        proximoTexto();
        assertThat(emUso).hasValue(0);
        assertThat(salvos).hasValue(1);
    }

    @Test
    void naoAvisaOQueFoiRecusadoOuDesfeito() throws Exception {
        agendar("2030-01-15T14:00").andExpect(status().isCreated());
        proximoTexto();

        agendar("2030-01-15T14:00").andExpect(status().isConflict());
        agendar("2030-01-15T14:15").andExpect(status().is(422));
        agendar("2030-01-15T20:00").andExpect(status().is(422));
        mvc.perform(patch("/agendamentos/99/cancelar")).andExpect(status().isNotFound());
        transacao.executeWithoutResult(situacao -> {
            eventos.publishEvent(new Aviso(TipoAviso.AGENDADO, "Maria", "21988887777", "Corte", List.of(),
                    "Carlos", LocalDateTime.now()));
            situacao.setRollbackOnly();
        });

        assertThat(CALLMEBOT.pedidos.poll(500, TimeUnit.MILLISECONDS)).isNull();
    }

    /** Depois da resposta, a hospedagem pode parar a instância. O que ficasse para depois se perderia. */
    @Test
    void oAvisoSaiAntesDaResposta() throws Exception {
        CALLMEBOT.antesDeResponder(() -> esperar(new CountDownLatch(1), 300));

        agendar("2030-01-15T14:00").andExpect(status().isCreated());
        assertThat(CALLMEBOT.pedidos).hasSize(1);

        mvc.perform(patch("/agendamentos/1/cancelar")).andExpect(status().isOk());
        assertThat(CALLMEBOT.pedidos).hasSize(2);
        CALLMEBOT.pedidos.clear();
    }

    @Test
    void seOAvisoDemorarARespostaSaiNoTempoLimiteEOAgendamentoVale(CapturedOutput saida) throws Exception {
        CountDownLatch liberado = new CountDownLatch(1);
        CALLMEBOT.antesDeResponder(() -> esperar(liberado, 30_000));

        agendar("2030-01-15T14:00").andExpect(status().isCreated());

        assertThat(CALLMEBOT.pedidos).as("o CallMeBot ainda está preso").isEmpty();
        assertThat(contarAgendamentos()).isEqualTo(1);
        assertThat(saida.getAll()).contains("Aviso não enviado: não respondeu em 3000 ms.");
        liberado.countDown();
        proximoTexto();
    }

    @Test
    void seOAvisoFalharOAgendamentoValeEOLogNaoMostraNadaPrivado(CapturedOutput saida) throws Exception {
        CALLMEBOT.responder(203, "APIKey chave-inventada is invalid for +5521977776666");

        agendar("2030-01-15T14:00").andExpect(status().isCreated());
        proximoTexto();

        assertThat(contarAgendamentos()).isEqualTo(1);
        assertThat(saida.getAll()).contains("Aviso não enviado", "HTTP 203")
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

    private String proximoTexto() throws InterruptedException {
        Pedido pedido = CALLMEBOT.pedidos.poll(10, TimeUnit.SECONDS);
        assertThat(pedido).as("nenhum aviso chegou").isNotNull();
        return pedido.campos().get("text");
    }

    private int contarAgendamentos() {
        return jdbc.queryForObject("SELECT count(*) FROM agendamentos", Integer.class);
    }

    private static void esperar(CountDownLatch liberado, long milissegundos) {
        try {
            liberado.await(milissegundos, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
