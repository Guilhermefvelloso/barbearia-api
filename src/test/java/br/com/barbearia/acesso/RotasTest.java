package br.com.barbearia.acesso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Quem abre cada rota, com e sem login. É ignorado se o Docker estiver fechado. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@Sql(statements = """
        TRUNCATE agendamentos_adicionais, agendamentos, datas_fechadas, barbeiros_dias, barbeiros_servicos, clientes,
        barbeiros, servicos RESTART IDENTITY;
        INSERT INTO clientes (nome, telefone) VALUES ('Maria', '21988887777');
        INSERT INTO barbeiros (nome, inicio_expediente, fim_expediente) VALUES ('Carlos', '09:00', '18:00');
        INSERT INTO servicos (nome, duracao_minutos, preco) VALUES ('Corte', 30, 45.00);
        INSERT INTO barbeiros_servicos (barbeiro_id, servico_id) VALUES (1, 1);
        INSERT INTO barbeiros_dias (barbeiro_id, dia) SELECT id, unnest(ARRAY ['SEGUNDA', 'TERCA', 'QUARTA', 'QUINTA',
        'SEXTA', 'SABADO', 'DOMINGO']) FROM barbeiros;
        INSERT INTO agendamentos (cliente_id, barbeiro_id, servico_id, inicio, fim, preco)
        VALUES (1, 1, 1, '2030-01-15 09:00', '2030-01-15 09:30', 45.00);""")
class RotasTest {

    /** As únicas da API que abrem sem login. Para abrir outra, é preciso mudar o SegurancaConfig e esta lista. */
    private static final Set<Rota> PUBLICAS = Set.of(
            new Rota("GET", "/barbearia"),
            new Rota("GET", "/sessao"),
            new Rota("GET", "/servicos"),
            new Rota("GET", "/barbeiros"),
            new Rota("GET", "/barbeiros/{id}/horarios-livres"),
            new Rota("GET", "/barbeiros/{id}/dias-livres"),
            new Rota("GET", "/barbeiros/{id}/dias-fechados"),
            new Rota("POST", "/agendamentos/por-telefone"),
            new Rota("POST", "/meu-horario"),
            new Rota("POST", "/meu-horario/cancelar"));

    private record Rota(String metodo, String caminho) {

        /** Com um id que não existe, nenhum teste daqui altera os dados. */
        MockHttpServletRequestBuilder pedido() {
            return request(HttpMethod.valueOf(metodo), caminho, Stream.of(caminho.split("/"))
                    .filter(parte -> parte.startsWith("{")).map(parte -> 999).toArray());
        }

        boolean grava() {
            return !metodo.equals("GET");
        }

        @Override
        public String toString() {
            return metodo + " " + caminho;
        }
    }

    /** Faz o papel de um endpoint novo, que ninguém pôs em lista nenhuma. A página nova é a pagina-nova.html dos testes. */
    @TestConfiguration
    static class EndpointNovo {

        @RestController
        static class NovidadeController {

            @GetMapping("/novidade")
            String ver() {
                return "nova";
            }

            @PostMapping("/novidade")
            String gravar() {
                return "nova";
            }
        }
    }

    @Container
    @ServiceConnection
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ApplicationContext contexto;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mapeadas;

    // ---------- Endpoints ----------

    @TestFactory
    Stream<DynamicTest> semLoginSoAsPublicasAbrem() {
        return rotas().map(rota -> dynamicTest(rota.toString(), () -> {
            ResultActions resposta = mvc.perform(rota.pedido().with(csrf()));
            if (PUBLICAS.contains(rota)) {
                assertThat(statusDa(resposta)).isNotIn(401, 403, 302, 500);
            } else {
                resposta.andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.detail").value("Entre na área da barbearia para continuar."));
            }
        }));
    }

    @TestFactory
    Stream<DynamicTest> comLoginTodasAbrem() {
        return rotas().map(rota -> dynamicTest(rota.toString(), () ->
                assertThat(statusDa(mvc.perform(rota.pedido().with(user("admin")).with(csrf())))).isNotIn(401, 403)));
    }

    @TestFactory
    Stream<DynamicTest> semOTokenNenhumaGravaNemComLogin() {
        return Stream.concat(rotas().filter(Rota::grava), Stream.of(new Rota("POST", "/entrar"), new Rota("POST", "/sair")))
                .map(rota -> dynamicTest(rota.toString(), () -> {
                    mvc.perform(rota.pedido().with(user("admin"))).andExpect(status().isForbidden());
                    mvc.perform(rota.pedido().with(user("admin")).with(csrf().useInvalidToken()))
                            .andExpect(status().isForbidden())
                            .andExpect(jsonPath("$.detail").value("O pedido foi recusado por segurança. Tente de novo."));
                }));
    }

    @Test
    void aListaDasPublicasEstaEmDiaEOEndpointNovoNaoEstaNela() {
        assertThat(rotas()).containsAll(PUBLICAS)
                .contains(new Rota("GET", "/novidade"), new Rota("POST", "/novidade"), new Rota("GET", "/clientes"))
                .hasSizeGreaterThan(30);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/servicos?ativo=false", "/barbeiros?ativo=false", "/servicos?ativo=true",
            "/barbeiros?ativo", "/servicos/1", "/barbeiros/1", "/datas-fechadas", "/agendamentos/em-dias-fechados"})
    void oRestoDosCadastrosTambemPedeLogin(String caminho) throws Exception {
        mvc.perform(get(caminho)).andExpect(status().isUnauthorized());
    }

    /** Quem vigia se o site está no ar costuma usar HEAD. */
    @ParameterizedTest
    @CsvSource({"/, 200", "/agendar.html, 200", "/servicos, 200", "/servicos?ativo=false, 401", "/agenda.html, 401",
            "/clientes, 401", "/nao-existe, 404"})
    void oHeadSegueAsRegrasDoGet(String caminho, int esperado) throws Exception {
        mvc.perform(head(caminho)).andExpect(status().is(esperado));
    }

    /** Endereços que tentam passar por um arquivo do site. O Spring Security recusa antes de procurar a rota. */
    @ParameterizedTest
    @ValueSource(strings = {"/css/../agenda.html", "/css/%2e%2e/clientes", "/css/..%2fclientes", "/css/..;/clientes",
            "/clientes;/css/base.css", "/css//../clientes"})
    void enderecoDisfarcadoNaoPassa(String caminho) throws Exception {
        mvc.perform(get(URI.create(caminho))).andExpect(status().isBadRequest());
    }

    // ---------- Endereços que não existem ----------

    /**
     * Inclui os quase iguais aos que existem e os malformados. O /meu-horario existe, mas só recebe dados: não é uma
     * página.
     */
    @ParameterizedTest
    @ValueSource(strings = {"/nao-existe", "/nao/existe/aqui", "/nao-existe.html", "/agenda", "/agendar", "/servicos/",
            "/SERVICOS", "/css/nao-existe.css", "/error/404", "/paginas/404.html", "/p%C3%A1gina?de=teste",
            "/meu-horario", "/agendar.html;a", "/css//base.css", "/agenda.html;/css/base.css", "/100%25"})
    void oEnderecoQueNaoExisteMostraAPagina404ComESemLogin(String caminho) throws Exception {
        for (ResultActions resposta : List.of(abrirNoNavegador(caminho),
                mvc.perform(get(URI.create(caminho)).accept(MediaType.TEXT_HTML).with(user("admin"))))) {
            resposta.andExpect(status().isNotFound())
                    .andExpect(content().contentType("text/html;charset=UTF-8"))
                    .andExpect(content().string(allOf(containsString("Página não encontrada"),
                            containsString("href=\"/\""), containsString("href=\"/agendar.html\""), not(containsString("{{")))));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/nao-existe", "/servicos/", "/SERVICOS", "/css/nao-existe.css"})
    void umaChamadaDaApiAUmEnderecoQueNaoExisteRecebeOErroEmJson(String caminho) throws Exception {
        for (ResultActions resposta : List.of(mvc.perform(get(caminho)), mvc.perform(get(caminho).with(user("admin"))),
                mvc.perform(post(caminho).with(csrf())))) {
            resposta.andExpect(status().isNotFound())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.detail").value("Esse endereço não existe."));
        }
    }

    /** O login continua na frente de tudo o que existe, mesmo com o método ou os parâmetros errados. */
    @Test
    void oErro404NaoTomaOLugarDoLogin() throws Exception {
        for (MockHttpServletRequestBuilder pedido : List.of(delete("/clientes"), post("/agendamentos/1"),
                get("/agendamentos/agenda"), get("/clientes/999"), get("/clientes/abc"), put("/servicos"))) {
            mvc.perform(pedido.with(csrf())).andExpect(status().isUnauthorized());
        }
    }

    // ---------- Páginas ----------

    @ParameterizedTest
    @ValueSource(strings = {"/", "/index.html", "/agendar.html", "/meu-horario.html", "/entrar.html", "/css/base.css",
            "/js/api.js", "/js/gsap/gsap.min.js", "/img/marca.svg", "/img/fotos/corte.jpg", "/fontes/navalha.ttf"})
    void oSiteAbreSemLoginEPodeFicarGuardadoNoNavegador(String caminho) throws Exception {
        abrirNoNavegador(caminho).andExpect(status().isOk()).andExpect(header().doesNotExist("Cache-Control"));
    }

    @ParameterizedTest
    @CsvSource({
            "/agenda.html,               /entrar.html?voltar=%2Fagenda.html",
            "/agenda.html?periodo=semana&barbeiro=2, /entrar.html?voltar=%2Fagenda.html%3Fperiodo%3Dsemana%26barbeiro%3D2",
            "/cadastros.html,            /entrar.html?voltar=%2Fcadastros.html",
            "/swagger-ui.html,           /entrar.html?voltar=%2Fswagger-ui.html",
            "/swagger-ui/index.html,     /entrar.html?voltar=%2Fswagger-ui%2Findex.html",
            "/v3/api-docs,               /entrar.html?voltar=%2Fv3%2Fapi-docs",
            "/clientes,                  /entrar.html?voltar=%2Fclientes",
            "/clientes/999,              /entrar.html?voltar=%2Fclientes%2F999",
            "/novidade,                  /entrar.html?voltar=%2Fnovidade",
            "/pagina-nova.html,          /entrar.html?voltar=%2Fpagina-nova.html"})
    void semLoginAPaginaRestritaLevaAoLoginELembraParaOndeVoltar(String caminho, String login) throws Exception {
        abrirNoNavegador(caminho).andExpect(status().isFound()).andExpect(header().string("Location", login));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/agenda.html", "/cadastros.html", "/pagina-nova.html", "/swagger-ui/index.html",
            "/v3/api-docs"})
    void comLoginAPaginaAbreENaoFicaGuardadaNoNavegador(String caminho) throws Exception {
        mvc.perform(get(caminho).accept(MediaType.TEXT_HTML, MediaType.ALL).with(user("admin")))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }

    // ---------- Dados dos clientes ----------

    @Test
    void nenhumaPublicaMostraDadosDosClientes() throws Exception {
        String agendado = corpo(post("/agendamentos/por-telefone"), """
                {"cliente": {"nome": "Outra pessoa", "telefone": "21988887777"}, "barbeiroId": 1, "servicoId": 1,
                 "inicio": "2030-01-15T14:00"}""");
        String horario = """
                {"codigo": "%s", "telefone": "21988887777"}""".formatted(JsonPath.<String>read(agendado, "$.codigo"));

        List<String> respostas = List.of(
                agendado,
                corpo(get("/barbearia"), ""),
                corpo(get("/sessao"), ""),
                corpo(get("/servicos"), ""),
                corpo(get("/barbeiros"), ""),
                corpo(get("/barbeiros/1/horarios-livres?data=2030-01-15&servicoId=1"), ""),
                corpo(get("/barbeiros/1/dias-livres?de=2030-01-15&ate=2030-01-16&servicoId=1"), ""),
                corpo(get("/barbeiros/1/dias-fechados?de=2030-01-15&ate=2030-01-16"), ""),
                corpo(post("/meu-horario"), horario),
                corpo(post("/meu-horario/cancelar"), horario));

        assertThat(respostas).hasSameSizeAs(PUBLICAS).allSatisfy(resposta -> assertThat(resposta)
                .doesNotContain("Maria", "Outra pessoa", "988887777", "98888-7777").doesNotContainIgnoringCase("cliente"));
    }

    @Test
    void naoExisteUsuarioNemSenhaPadrao() {
        assertThat(contexto.getBeanNamesForType(UserDetailsService.class)).isEmpty();
    }

    @Test
    void semUsuarioESenhaDefinidosOLoginExplica() throws Exception {
        mvc.perform(post("/entrar").param("usuario", "admin").param("senha", "admin").with(csrf()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(startsWith("A área está bloqueada")));
    }

    /** Todas as que existem na API, inclusive as do Swagger e a de erro. */
    private Stream<Rota> rotas() {
        return mapeadas.getHandlerMethods().keySet().stream().flatMap(info -> {
            Set<RequestMethod> metodos = info.getMethodsCondition().getMethods();
            return info.getPatternValues().stream().flatMap(caminho -> metodos.isEmpty()
                    ? Stream.of(new Rota("GET", caminho), new Rota("POST", caminho))
                    : metodos.stream().map(metodo -> new Rota(metodo.name(), caminho)));
        }).distinct();
    }

    private ResultActions abrirNoNavegador(String caminho) throws Exception {
        return mvc.perform(get(URI.create(caminho)).accept(MediaType.TEXT_HTML, MediaType.APPLICATION_XHTML_XML, MediaType.ALL));
    }

    private String corpo(MockHttpServletRequestBuilder pedido, String json) throws Exception {
        MockHttpServletResponse resposta = mvc.perform(pedido.with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json)).andReturn().getResponse();
        assertThat(resposta.getStatus()).isBetween(200, 201);
        return resposta.getContentAsString();
    }

    private static int statusDa(ResultActions resposta) {
        return resposta.andReturn().getResponse().getStatus();
    }
}
