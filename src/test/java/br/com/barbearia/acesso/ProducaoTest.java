package br.com.barbearia.acesso;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;

import br.com.barbearia.comum.LimiteDeTentativas;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** O perfil que o Dockerfile liga. O banco daqui não tem SSL, então a conexão é conferida só na configuração. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "PGHOST=banco.exemplo", "PGDATABASE=exemplo", "PGUSER=exemplo", "PGPASSWORD=exemplo",
        "barbearia.admin.usuario=" + ProducaoTest.USUARIO, "barbearia.admin.senha=" + ProducaoTest.SENHA})
@ActiveProfiles("producao")
@Testcontainers(disabledWithoutDocker = true)
class ProducaoTest {

    static final String USUARIO = "dona";
    static final String SENHA = "uma frase inventada";
    private static final String VISITANTE = "203.0.113.1";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17");

    @LocalServerPort
    private int porta;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private HikariDataSource conexoes;

    @BeforeEach
    void zerarTentativas() {
        jdbc.execute("TRUNCATE tentativas");
    }

    /** Lê o arquivo direto, para uma variável de ambiente deste computador não mudar o resultado. */
    @Test
    void oBancoVemSoDasVariaveisSemSenhaPadraoESempreComSsl() throws Exception {
        PropertySource<?> producao = new YamlPropertySourceLoader()
                .load("producao", new ClassPathResource("application-producao.yml")).getFirst();

        for (String url : List.of("spring.datasource.url", "spring.flyway.url")) {
            assertThat(producao.getProperty(url)).asString().contains("sslmode=verify-full").doesNotContain("PGPASSWORD");
        }
        assertThat(producao.getProperty("spring.datasource.password")).hasToString("${PGPASSWORD}");
        assertThat(producao.getProperty("spring.flyway.password")).hasToString("${PGPASSWORD}");
    }

    @Test
    void abrePoucasConexoesComOBanco() {
        assertThat(conexoes.getMaximumPoolSize()).isEqualTo(2);
        assertThat(conexoes.getMinimumIdle()).isZero();
    }

    /** O proxy da Vercel recebe HTTPS, mas fala com a API por HTTP. */
    @Test
    void osCookiesSoVoltamPorHttps() throws Exception {
        Navegador navegador = new Navegador(porta, VISITANTE);

        assertThat(navegador.entrar(USUARIO, SENHA).statusCode()).isEqualTo(204);

        assertThat(navegador.recebido("SESSION")).contains("; Secure", "; HttpOnly", "; SameSite=Lax");
        assertThat(navegador.recebido("XSRF-TOKEN")).contains("; Secure");
        assertThat(navegador.estaDentro()).isTrue();
    }

    @Test
    void exigeHttpsSemMexerNosSubdominios() throws Exception {
        assertThat(new Navegador(porta, VISITANTE).pedir("GET", "/", null).headers().firstValue("Strict-Transport-Security"))
                .hasValueSatisfying(regra -> assertThat(regra).contains("max-age=").doesNotContain("includeSubDomains"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/swagger-ui.html", "/swagger-ui/index.html", "/v3/api-docs", "/v3/api-docs.yaml",
            "/v3/api-docs/swagger-config"})
    void oSwaggerNaoExisteNemParaQuemEntrou(String caminho) throws Exception {
        Navegador navegador = new Navegador(porta, VISITANTE);
        assertThat(navegador.pedir("GET", caminho, null).statusCode()).isEqualTo(401);

        navegador.entrar(USUARIO, SENHA);
        assertThat(navegador.pedir("GET", caminho, null).statusCode()).isEqualTo(404);
    }

    /** O proxy da Vercel escreve o último endereço. Os outros vieram de quem fez o pedido. */
    @ParameterizedTest
    @CsvSource({
            "203.0.113.1,                              203.0.113.1",
            "'198.51.100.9, 203.0.113.1',              203.0.113.1",
            "'198.51.100.9,10.0.0.1 , 203.0.113.1 ',   203.0.113.1",
            "2001:db8:1:2::5,                          20010db800010002"})
    void contaOsErrosPeloEnderecoQueAVercelInforma(String cabecalho, String rede) throws Exception {
        Navegador curioso = new Navegador(porta, cabecalho);
        curioso.doProxy.put("Forwarded", "for=198.51.100.7;proto=http");
        curioso.doProxy.put("X-Real-IP", "198.51.100.8");
        curioso.doProxy.put("X-Forwarded-Proto", "http");

        assertThat(curioso.entrar(USUARIO, "tentativa").statusCode()).isEqualTo(401);

        assertThat(jdbc.queryForList("SELECT rede FROM tentativas", String.class)).containsExactly(rede);
    }

    /** Sem um IP no lugar certo, vale o de quem se conectou. Assim, um texto qualquer não vira uma rede nova. */
    @ParameterizedTest
    @ValueSource(strings = {"", "desconhecido", "203.0.113.1, <script>", "203.0.113.1,"})
    void ignoraOQueNaoEUmEndereco(String cabecalho) throws Exception {
        new Navegador(porta, cabecalho).entrar(USUARIO, "tentativa");

        assertThat(jdbc.queryForList("SELECT rede FROM tentativas", String.class))
                .singleElement().asString().isIn("127.0.0.1", "0000000000000000");
    }

    @Test
    void trocarOComecoDoCabecalhoNaoDaMaisTentativas() throws Exception {
        for (int i = 0; i < LimiteDeTentativas.MAXIMO_DE_ERROS; i++) {
            HttpResponse<String> errada =
                    new Navegador(porta, "198.51.100." + i + ", " + VISITANTE).entrar(USUARIO, "tentativa " + i);
            assertThat(errada.statusCode()).isEqualTo(401);
        }

        assertThat(new Navegador(porta, "192.0.2.77, " + VISITANTE).entrar(USUARIO, SENHA).statusCode()).isEqualTo(429);
        assertThat(new Navegador(porta, "203.0.113.2").entrar(USUARIO, SENHA).statusCode()).isEqualTo(204);
    }
}
