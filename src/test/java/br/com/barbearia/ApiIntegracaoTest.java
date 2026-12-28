package br.com.barbearia;

import static br.com.barbearia.TamanhoDasRespostasTest.LIMITE_DA_VERCEL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Sobe a API com um PostgreSQL descartável. É ignorado se o Docker estiver fechado.
 * Os dados da barbearia ficam vazios aqui, mesmo num computador onde já foram preenchidos.
 */
@SpringBootTest(properties = {
        "barbearia.dados.nome=",
        "barbearia.dados.whatsapp=",
        "barbearia.dados.endereco=",
        "barbearia.dados.instagram="})
@AutoConfigureMockMvc
@Import(ComoAdministrador.class)
@Testcontainers(disabledWithoutDocker = true)
@Sql(statements = """
        TRUNCATE agendamentos_adicionais, agendamentos, datas_fechadas, barbeiros_dias, barbeiros_servicos, clientes,
        barbeiros, servicos RESTART IDENTITY;""")
class ApiIntegracaoTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void cadastraBuscaAtualizaEExcluiCliente() throws Exception {
        enviar(post("/clientes"), """
                {"nome": "João", "telefone": "(21) 99999-1234"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.telefone").value("21999991234"));

        enviar(put("/clientes/1"), """
                {"nome": "João Silva", "telefone": "21999991234"}""")
                .andExpect(status().isOk());

        mvc.perform(get("/clientes/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("João Silva"));

        mvc.perform(delete("/clientes/1")).andExpect(status().isNoContent());
        mvc.perform(get("/clientes/1")).andExpect(status().isNotFound());
    }

    @Test
    void listaOsClientesEmPaginasQueCabemNaVercel() throws Exception {
        jdbc.update("""
                INSERT INTO clientes (nome, telefone)
                SELECT repeat('ã', 95) || lpad(n::text, 5, '0'), 21900000000 + n FROM generate_series(1, 1001) n""");

        String primeira = mvc.perform(get("/clientes")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1000))
                .andExpect(jsonPath("$[999].id").value(1000))
                .andReturn().getResponse().getContentAsString();
        assertThat(primeira.getBytes(StandardCharsets.UTF_8)).hasSizeLessThan(LIMITE_DA_VERCEL);

        mvc.perform(get("/clientes").param("pagina", "2")).andExpect(jsonPath("$[*].id", contains(1001)));
        mvc.perform(get("/clientes").param("pagina", "1000000")).andExpect(jsonPath("$", empty()));
        mvc.perform(get("/clientes").param("pagina", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/clientes").param("pagina", "1000001")).andExpect(status().isBadRequest());
    }

    @Test
    void recusaTelefoneRepetido() throws Exception {
        String json = """
                {"nome": "João", "telefone": "21999991234"}""";
        enviar(post("/clientes"), json).andExpect(status().isCreated());
        enviar(post("/clientes"), json).andExpect(status().isConflict());
    }

    @Test
    void mostraOsCamposInvalidos() throws Exception {
        enviar(post("/clientes"), """
                {"nome": "", "telefone": "123"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nome").value("Informe o nome"))
                .andExpect(jsonPath("$.campos.telefone").exists());
    }

    @Test
    void recusaExpedienteInvertido() throws Exception {
        cadastrarServico("Corte", "CORTE");

        enviar(post("/barbeiros"), """
                {"nome": "Carlos", "inicioExpediente": "18:00", "fimExpediente": "09:00", "dias": ["SEXTA"],
                 "servicoIds": [1]}""")
                .andExpect(status().is(422));
    }

    @Test
    void barbeiroDesativadoSaiDaListaEVoltaAoReativar() throws Exception {
        cadastrarServico("Corte", "CORTE");
        cadastrarBarbeiro("Carlos", "1").andExpect(jsonPath("$.inicioExpediente").value("09:00"));
        cadastrarBarbeiro("Pedro", "1");

        mvc.perform(delete("/barbeiros/1")).andExpect(status().isNoContent());

        mvc.perform(get("/barbeiros")).andExpect(jsonPath("$[*].nome", contains("Pedro")));
        mvc.perform(get("/barbeiros?ativo=false")).andExpect(jsonPath("$[*].nome", contains("Carlos")));
        mvc.perform(get("/barbeiros/1")).andExpect(jsonPath("$.ativo").value(false));

        mvc.perform(patch("/barbeiros/1/reativar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(true));

        mvc.perform(get("/barbeiros"))
                .andExpect(jsonPath("$[*].nome", contains("Carlos", "Pedro")))
                .andExpect(jsonPath("$[0].servicos[*].nome", contains("Corte")));
        mvc.perform(get("/barbeiros?ativo=false")).andExpect(jsonPath("$", empty()));
        mvc.perform(patch("/barbeiros/99/reativar")).andExpect(status().isNotFound());
    }

    @Test
    void mostraETrocaOsServicosDeCadaBarbeiro() throws Exception {
        cadastrarServico("Corte", "CORTE");
        cadastrarServico("Barba", "BARBA");
        cadastrarServico("Luzes", "LUZES");
        cadastrarBarbeiro("Carlos", "1, 2, 2");
        cadastrarBarbeiro("Pedro", "3");

        mvc.perform(get("/barbeiros"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].servicos[*].nome", contains("Barba", "Corte")))
                .andExpect(jsonPath("$[0].servicos[*].desenho", contains("BARBA", "CORTE")))
                .andExpect(jsonPath("$[1].servicos[*].id", contains(3)));

        enviar(put("/barbeiros/1"), """
                {"nome": "Carlos", "inicioExpediente": "10:00", "fimExpediente": "19:00", "dias": ["SEXTA"],
                 "servicoIds": [1, 3]}""")
                .andExpect(status().isOk());

        mvc.perform(get("/barbeiros/1"))
                .andExpect(jsonPath("$.inicioExpediente").value("10:00"))
                .andExpect(jsonPath("$.servicos[*].nome", contains("Corte", "Luzes")));
        mvc.perform(get("/barbeiros/2")).andExpect(jsonPath("$.servicos[*].nome", contains("Luzes")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ", \"servicoIds\": null", ", \"servicoIds\": []"})
    void exigePeloMenosUmServicoNoBarbeiro(String servicos) throws Exception {
        enviar(post("/barbeiros"), """
                {"nome": "Carlos", "inicioExpediente": "09:00", "fimExpediente": "18:00", "dias": ["SEXTA"]%s}"""
                .formatted(servicos))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.servicoIds").value("Escolha pelo menos um serviço"));
    }

    @Test
    void mostraETrocaOsDiasDeCadaBarbeiroNaOrdemDaSemana() throws Exception {
        cadastrarServico("Corte", "CORTE");
        String json = """
                {"nome": "Carlos", "inicioExpediente": "09:00", "fimExpediente": "18:00", "dias": [%s],
                 "servicoIds": [1]}""";
        enviar(post("/barbeiros"), json.formatted("\"SABADO\", \"TERCA\", \"SABADO\""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dias", contains("TERCA", "SABADO")));
        cadastrarBarbeiro("Pedro", "1");

        enviar(put("/barbeiros/1"), json.formatted("\"DOMINGO\", \"SEGUNDA\"")).andExpect(status().isOk());

        mvc.perform(get("/barbeiros"))
                .andExpect(jsonPath("$[0].dias", contains("SEGUNDA", "DOMINGO")))
                .andExpect(jsonPath("$[1].dias", contains("SEXTA")));
        mvc.perform(get("/barbeiros/1")).andExpect(jsonPath("$.dias", contains("SEGUNDA", "DOMINGO")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ", \"dias\": null", ", \"dias\": []"})
    void exigePeloMenosUmDiaDeTrabalho(String dias) throws Exception {
        cadastrarServico("Corte", "CORTE");

        enviar(post("/barbeiros"), """
                {"nome": "Carlos", "inicioExpediente": "09:00", "fimExpediente": "18:00", "servicoIds": [1]%s}"""
                .formatted(dias))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.dias").value("Escolha pelo menos um dia"));
        mvc.perform(get("/barbeiros")).andExpect(jsonPath("$", empty()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"FERIADO\"", "\"segunda\"", "null"})
    void recusaDiaQueNaoExiste(String dia) throws Exception {
        cadastrarServico("Corte", "CORTE");

        enviar(post("/barbeiros"), """
                {"nome": "Carlos", "inicioExpediente": "09:00", "fimExpediente": "18:00", "dias": [%s],
                 "servicoIds": [1]}""".formatted(dia)).andExpect(status().isBadRequest());
    }

    @Test
    void recusaBarbeiroComServicoInexistenteOuDesativado() throws Exception {
        cadastrarServico("Corte", "CORTE");
        cadastrarServico("Luzes", "LUZES");
        cadastrarBarbeiro("Carlos", "1");
        mvc.perform(delete("/servicos/2")).andExpect(status().isNoContent());
        String json = """
                {"nome": "Carlos", "inicioExpediente": "09:00", "fimExpediente": "18:00", "dias": ["SEXTA"],
                 "servicoIds": [1, %s]}""";

        enviar(put("/barbeiros/1"), json.formatted(99))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Serviço 99 não encontrado."));
        enviar(put("/barbeiros/1"), json.formatted(2))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail").value("O serviço Luzes está desativado."));
        enviar(put("/barbeiros/1"), json.formatted((Object) null)).andExpect(status().isBadRequest());

        mvc.perform(get("/barbeiros/1")).andExpect(jsonPath("$.servicos[*].id", contains(1)));
    }

    @Test
    void servicoDesativadoSaiDoBarbeiroEVoltaComEleAoReativar() throws Exception {
        cadastrarServico("Corte", "CORTE");
        cadastrarServico("Luzes", "LUZES");
        cadastrarBarbeiro("Carlos", "1, 2");

        mvc.perform(delete("/servicos/2")).andExpect(status().isNoContent());
        mvc.perform(get("/servicos")).andExpect(jsonPath("$[*].nome", contains("Corte")));
        mvc.perform(get("/servicos?ativo=false")).andExpect(jsonPath("$[*].nome", contains("Luzes")));
        enviar(put("/barbeiros/1"), """
                {"nome": "Carlos", "inicioExpediente": "09:00", "fimExpediente": "18:00", "dias": ["SEXTA"],
                 "servicoIds": [1]}""")
                .andExpect(jsonPath("$.servicos[*].nome", contains("Corte")));

        mvc.perform(patch("/servicos/2/reativar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(true));

        mvc.perform(get("/servicos")).andExpect(jsonPath("$[*].nome", contains("Corte", "Luzes")));
        mvc.perform(get("/barbeiros/1")).andExpect(jsonPath("$.servicos[*].nome", contains("Corte", "Luzes")));
        mvc.perform(patch("/servicos/99/reativar")).andExpect(status().isNotFound());
    }

    @Test
    void cadastraServicoERecusaPrecoNegativo() throws Exception {
        cadastrarServico("Corte", "CORTE").andExpect(jsonPath("$.duracaoMinutos").value(30));

        enviar(post("/servicos"), """
                {"nome": "Barba", "duracaoMinutos": 20, "preco": -1, "desenho": "BARBA"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.preco").exists());
    }

    @Test
    void trocaODesenhoDoServicoERecusaUmQueNaoExiste() throws Exception {
        cadastrarServico("Corte", "CORTE").andExpect(jsonPath("$.desenho").value("CORTE"));
        String json = """
                {"nome": "Corte", "duracaoMinutos": 30, "preco": 45.00%s}""";

        enviar(put("/servicos/1"), json.formatted(", \"desenho\": \"NEVOU\"")).andExpect(status().isOk());
        enviar(put("/servicos/1"), json.formatted(", \"desenho\": \"TESOURA\"")).andExpect(status().isBadRequest());
        enviar(put("/servicos/1"), json.formatted(""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.desenho").value("Escolha o desenho"));

        mvc.perform(get("/servicos/1")).andExpect(jsonPath("$.desenho").value("NEVOU"));
    }

    @Test
    void semDadosDaBarbeariaNaoInventaNada() throws Exception {
        mvc.perform(get("/barbearia")).andExpect(status().isOk()).andExpect(content().json("{}", JsonCompareMode.STRICT));
    }

    private ResultActions cadastrarServico(String nome, String desenho) throws Exception {
        return enviar(post("/servicos"), """
                {"nome": "%s", "duracaoMinutos": 30, "preco": 45.00, "desenho": "%s"}""".formatted(nome, desenho))
                .andExpect(status().isCreated());
    }

    private ResultActions cadastrarBarbeiro(String nome, String servicoIds) throws Exception {
        return enviar(post("/barbeiros"), """
                {"nome": "%s", "inicioExpediente": "09:00", "fimExpediente": "18:00", "dias": ["SEXTA"],
                 "servicoIds": [%s]}"""
                .formatted(nome, servicoIds))
                .andExpect(status().isCreated());
    }

    private ResultActions enviar(MockHttpServletRequestBuilder pedido, String json) throws Exception {
        return mvc.perform(pedido.contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
