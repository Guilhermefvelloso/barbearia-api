package br.com.barbearia;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Sobe a API com um PostgreSQL descartável. É ignorado se o Docker estiver fechado. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@Sql(statements = "TRUNCATE agendamentos, clientes, barbeiros, servicos RESTART IDENTITY")
class ApiIntegracaoTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17");

    @Autowired
    private MockMvc mvc;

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
        enviar(post("/barbeiros"), """
                {"nome": "Carlos", "inicioExpediente": "18:00", "fimExpediente": "09:00"}""")
                .andExpect(status().is(422));
    }

    @Test
    void barbeiroDesativadoSaiDaListaMasContinuaNoBanco() throws Exception {
        enviar(post("/barbeiros"), """
                {"nome": "Carlos", "inicioExpediente": "09:00", "fimExpediente": "18:00"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.inicioExpediente").value("09:00"));

        mvc.perform(delete("/barbeiros/1")).andExpect(status().isNoContent());

        mvc.perform(get("/barbeiros")).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/barbeiros/1")).andExpect(jsonPath("$.ativo").value(false));
    }

    @Test
    void cadastraServicoERecusaPrecoNegativo() throws Exception {
        enviar(post("/servicos"), """
                {"nome": "Corte", "duracaoMinutos": 30, "preco": 45.00}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.duracaoMinutos").value(30));

        enviar(post("/servicos"), """
                {"nome": "Barba", "duracaoMinutos": 20, "preco": -1}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.preco").exists());
    }

    private ResultActions enviar(MockHttpServletRequestBuilder pedido, String json) throws Exception {
        return mvc.perform(pedido.contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
