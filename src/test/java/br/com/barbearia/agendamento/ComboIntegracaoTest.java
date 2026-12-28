package br.com.barbearia.agendamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.barbearia.ComoAdministrador;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Os combos do pedido até o banco. É ignorado se o Docker estiver fechado.
 * Carlos faz tudo. João faz corte, barba e sobrancelha, mas não o combo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ComoAdministrador.class)
@Testcontainers(disabledWithoutDocker = true)
@Sql(statements = """
        TRUNCATE agendamentos_adicionais, agendamentos, datas_fechadas, barbeiros_dias, barbeiros_servicos, clientes,
        barbeiros, servicos RESTART IDENTITY;
        INSERT INTO barbeiros (nome, inicio_expediente, fim_expediente)
        VALUES ('Carlos', '09:00', '18:00'), ('João', '09:00', '18:00');
        INSERT INTO servicos (nome, duracao_minutos, preco, desenho)
        VALUES ('Corte', 30, 30.00, 'CORTE'), ('Barba', 20, 15.00, 'BARBA'),
               ('Corte e barba', 45, 40.00, 'CORTE_E_BARBA'), ('Sobrancelha', 10, 5.00, 'SOBRANCELHA'),
               ('Nevou', 120, 85.00, 'NEVOU'), ('Luzes', 90, 80.00, 'LUZES');
        INSERT INTO barbeiros_servicos (barbeiro_id, servico_id) SELECT 1, id FROM servicos;
        INSERT INTO barbeiros_servicos (barbeiro_id, servico_id) VALUES (2, 1), (2, 2), (2, 4);
        INSERT INTO barbeiros_dias (barbeiro_id, dia) SELECT id, unnest(ARRAY ['SEGUNDA', 'TERCA', 'QUARTA', 'QUINTA',
        'SEXTA', 'SABADO', 'DOMINGO']) FROM barbeiros;""")
class ComboIntegracaoTest {

    private static final long CARLOS = 1;
    private static final long JOAO = 2;
    private static final long CORTE = 1;
    private static final long BARBA = 2;
    private static final long CORTE_E_BARBA = 3;
    private static final long SOBRANCELHA = 4;
    private static final String TEM_COMBO = "Corte e Barba juntos têm combo, que sai mais barato. Escolha Corte e barba.";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @ParameterizedTest
    @CsvSource({"1, 2", "2, 1", "4, '1, 2'"})
    void comOComboDisponivelRecusaCorteEBarbaSeparados(long servico, String adicionais) throws Exception {
        agendar(CARLOS, servico, adicionais).andExpect(status().is(422)).andExpect(jsonPath("$.detail").value(TEM_COMBO));
        jdbc.update("INSERT INTO clientes (nome, telefone) VALUES ('Ana', '21999991234')");
        mvc.perform(post("/agendamentos").contentType(MediaType.APPLICATION_JSON).content("""
                {"clienteId": 2, "barbeiroId": 1, "servicoId": %d, "adicionalIds": [%s], "inicio": "2030-01-15T14:00"}"""
                .formatted(servico, adicionais)))
                .andExpect(status().is(422)).andExpect(jsonPath("$.detail").value(TEM_COMBO));
        String ids = "&servicoId=%d&adicionalIds=%s".formatted(servico, adicionais.replace(" ", ""));
        for (String consulta : new String[] {"horarios-livres?data=2030-01-15", "dias-livres?de=2030-01-15&ate=2030-01-16"}) {
            mvc.perform(get("/barbeiros/1/" + consulta + ids))
                    .andExpect(status().is(422)).andExpect(jsonPath("$.detail").value(TEM_COMBO));
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM agendamentos", Integer.class)).isZero();
    }

    @Test
    void quemNaoFazOComboContinuaMarcandoSeparados() throws Exception {
        agendar(JOAO, CORTE, "2").andExpect(status().isCreated()).andExpect(jsonPath("$.preco").value(45.0));
    }

    @Test
    void semEconomiaOuComOComboDesativadoVoltaAAceitarSeparados() throws Exception {
        mvc.perform(put("/servicos/3").contentType(MediaType.APPLICATION_JSON).content("""
                {"nome": "Corte e barba", "duracaoMinutos": 45, "preco": 45.00, "desenho": "CORTE_E_BARBA"}"""))
                .andExpect(status().isOk());
        agendar(CARLOS, CORTE, "2").andExpect(status().isCreated());
        mvc.perform(patch("/agendamentos/1/cancelar")).andExpect(status().isOk());

        mvc.perform(put("/servicos/3").contentType(MediaType.APPLICATION_JSON).content("""
                {"nome": "Corte e barba", "duracaoMinutos": 45, "preco": 40.00, "desenho": "CORTE_E_BARBA"}"""))
                .andExpect(status().isOk());
        agendar(CARLOS, CORTE, "2").andExpect(status().is(422));
        mvc.perform(delete("/servicos/3")).andExpect(status().isNoContent());
        agendar(CARLOS, CORTE, "2").andExpect(status().isCreated());
    }

    @ParameterizedTest
    @CsvSource({"1, 5, Corte e Nevou", "5, 6, Nevou e Luzes", "6, 3, Luzes e Corte e barba"})
    void recusaDoisServicosDeCabelo(long servico, String adicional, String nomes) throws Exception {
        agendar(CARLOS, servico, adicional).andExpect(status().is(422)).andExpect(jsonPath("$.detail")
                .value(nomes + " não podem ir no mesmo agendamento. Escolha só um serviço de cabelo."));
    }

    @Test
    void oCompletoApareceComOsServicosCertosNaAgendaENoMeuHorario() throws Exception {
        String codigo = JsonPath.read(agendar(CARLOS, CORTE_E_BARBA, "4").andExpect(status().isCreated())
                .andExpect(jsonPath("$.servicoNome").value("Corte e barba"))
                .andExpect(jsonPath("$.adicionais[*].nome", contains("Sobrancelha")))
                .andExpect(jsonPath("$.preco").value(45.0))
                .andReturn().getResponse().getContentAsString(), "$.codigo");

        agenda().andExpect(jsonPath("$.agendamentos[0].servicoNome").value("Corte e barba"))
                .andExpect(jsonPath("$.agendamentos[0].adicionais[*].nome", contains("Sobrancelha")))
                .andExpect(jsonPath("$.valorPrevisto").value(45.0));
        meuHorario(codigo).andExpect(jsonPath("$.servicoNome").value("Corte e barba"))
                .andExpect(jsonPath("$.servicoDesenho").value("CORTE_E_BARBA"))
                .andExpect(jsonPath("$.adicionais[*].nome", contains("Sobrancelha")))
                .andExpect(jsonPath("$.preco").value(45.0));
    }

    /** Marcado antes desta regra, quando os dois ainda iam separados. */
    @Test
    void umAntigoDeCorteEBarbaSeparadosContinuaAbrindoEPodeSerCancelado() throws Exception {
        jdbc.update("INSERT INTO clientes (nome, telefone) VALUES ('Maria', '21988887777')");
        jdbc.update("""
                INSERT INTO agendamentos (cliente_id, barbeiro_id, servico_id, inicio, fim, preco, codigo_resumo)
                VALUES (1, 1, 1, '2030-01-15 14:00', '2030-01-15 14:50', 45.00, ?)""", Codigo.resumir("ABCDE-FGHJK"));
        jdbc.update("INSERT INTO agendamentos_adicionais (agendamento_id, servico_id) VALUES (1, 2)");

        mvc.perform(get("/agendamentos/1")).andExpect(status().isOk()).andExpect(jsonPath("$.preco").value(45.0));
        agenda().andExpect(jsonPath("$.agendamentos[0].servicoNome").value("Corte"))
                .andExpect(jsonPath("$.agendamentos[0].adicionais[*].nome", contains("Barba")));
        meuHorario("ABCDE-FGHJK").andExpect(jsonPath("$.servicoNome").value("Corte"))
                .andExpect(jsonPath("$.adicionais[*].nome", contains("Barba")))
                .andExpect(jsonPath("$.podeCancelar").value(true));
        mvc.perform(patch("/agendamentos/1/cancelar")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADO"));
    }

    private ResultActions agendar(long barbeiro, long servico, String adicionais) throws Exception {
        return mvc.perform(post("/agendamentos/por-telefone").contentType(MediaType.APPLICATION_JSON).content("""
                {"cliente": {"nome": "Maria", "telefone": "21988887777"}, "barbeiroId": %d, "servicoId": %d,
                 "adicionalIds": [%s], "inicio": "2030-01-15T14:00"}""".formatted(barbeiro, servico, adicionais)));
    }

    private ResultActions agenda() throws Exception {
        return mvc.perform(get("/agendamentos/agenda?de=2030-01-15&ate=2030-01-15")).andExpect(status().isOk());
    }

    private ResultActions meuHorario(String codigo) throws Exception {
        return mvc.perform(post("/meu-horario").contentType(MediaType.APPLICATION_JSON).content("""
                {"codigo": "%s", "telefone": "21988887777"}""".formatted(codigo))).andExpect(status().isOk());
    }
}
