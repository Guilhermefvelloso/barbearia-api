package br.com.barbearia.acesso;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;

import br.com.barbearia.comum.LimiteDeTentativas;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * O login num servidor de verdade, porque é ele quem cria os cookies. É ignorado se o Docker estiver fechado.
 * Os pedidos passam por um proxy de faz de conta, que informa o HTTPS e o endereço de quem pediu.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "barbearia.admin.usuario=" + LoginTest.USUARIO,
        "barbearia.admin.senha=" + LoginTest.SENHA,
        "server.forward-headers-strategy=native"})
@Testcontainers(disabledWithoutDocker = true)
@ExtendWith(OutputCaptureExtension.class)
class LoginTest {

    static final String USUARIO = "dona.da.barbearia";
    /** Passa dos 72 bytes, o limite de alguns algoritmos. */
    static final String SENHA = "uma frase inventada, com acentuação & símbolos (100%), bem mais comprida que 72 bytes";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17");

    @LocalServerPort
    private int porta;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void entraUsaAAreaESai() throws Exception {
        Navegador navegador = new Navegador(porta, "203.0.113.1");
        assertThat(navegador.pedir("GET", "/agendamentos/recentes", null).statusCode()).isEqualTo(401);
        assertThat(navegador.pedir("GET", "/sessao", null).body()).isEqualTo("{\"entrou\":false}");
        assertThat(navegador.cookies).as("visitante não ganha sessão").containsOnlyKeys("XSRF-TOKEN");
        String tokenDeAntes = navegador.cookies.get("XSRF-TOKEN");

        assertThat(navegador.entrar(USUARIO, SENHA).statusCode()).isEqualTo(204);

        assertThat(navegador.cookies.get("XSRF-TOKEN")).isNotEqualTo(tokenDeAntes);
        assertThat(navegador.pedir("GET", "/sessao", null).body()).isEqualTo("{\"entrou\":true}");
        assertThat(navegador.pedir("GET", "/agendamentos/recentes", null).statusCode()).isEqualTo(200);
        String cliente = "{\"nome\": \"Maria\", \"telefone\": \"21988887777\"}";
        assertThat(navegador.pedir("POST", "/clientes", cliente).statusCode()).isEqualTo(201);

        String sessao = navegador.cookies.get("SESSION");
        assertThat(navegador.pedir("POST", "/sair", "").statusCode()).isEqualTo(204);
        assertThat(navegador.cookies).doesNotContainKey("SESSION");
        navegador.cookies.put("SESSION", sessao);
        assertThat(navegador.estaDentro()).as("a sessão antiga não vale mais").isFalse();
    }

    @Test
    void oCookieDaSessaoEProtegidoESoExigeHttpsQuandoHaHttps() throws Exception {
        Navegador semHttps = new Navegador(porta, "203.0.113.2");
        semHttps.entrar(USUARIO, SENHA);
        assertThat(semHttps.recebido("SESSION")).contains("; HttpOnly", "; SameSite=Lax").doesNotContain("Secure");

        Navegador comHttps = new Navegador(porta, "203.0.113.2");
        comHttps.doProxy.put("X-Forwarded-Proto", "https");
        comHttps.entrar(USUARIO, SENHA);
        assertThat(comHttps.recebido("SESSION")).contains("; HttpOnly", "; SameSite=Lax", "; Secure");
        assertThat(comHttps.recebido("XSRF-TOKEN")).contains("; Secure");
    }

    @Test
    void aSessaoAcabaDepoisDeOitoHorasSemUsoESaiDoBancoNoProximoLogin() throws Exception {
        Navegador navegador = new Navegador(porta, "203.0.113.7");
        navegador.entrar(USUARIO, SENHA);
        assertThat(navegador.estaDentro()).isTrue();
        assertThat(jdbc.queryForList("SELECT DISTINCT max_inactive_interval FROM spring_session", Integer.class))
                .containsExactly(8 * 60 * 60);

        jdbc.update("""
                UPDATE spring_session SET last_access_time = last_access_time - 28801000,
                    expiry_time = expiry_time - 28801000""");
        assertThat(navegador.estaDentro()).isFalse();

        jdbc.update("""
                INSERT INTO spring_session VALUES ('abandonada', 'abandonada', 0, 0, 28800, 28800000, NULL)""");
        new Navegador(porta, "203.0.113.7").entrar(USUARIO, SENHA);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM spring_session", Integer.class)).isEqualTo(1);
    }

    /** O que fica no banco não serve para entrar nem para descobrir a senha. */
    @Test
    void aSessaoNaoGuardaASenha() throws Exception {
        new Navegador(porta, "203.0.113.8").entrar(USUARIO, SENHA);

        assertThat(jdbc.queryForList("SELECT encode(attribute_bytes, 'escape') FROM spring_session_attributes",
                String.class)).isNotEmpty().allSatisfy(valor -> assertThat(valor).doesNotContain("uma frase inventada"));
    }

    /** Senão, alguém poderia plantar uma sessão no navegador da vítima e usá-la depois do login. */
    @Test
    void cadaLoginTrocaOIdDaSessao() throws Exception {
        Navegador navegador = new Navegador(porta, "203.0.113.3");
        navegador.cookies.put("SESSION", "PLANTADO");
        navegador.entrar(USUARIO, SENHA);
        String primeira = navegador.cookies.get("SESSION");
        navegador.entrar(USUARIO, SENHA);
        String segunda = navegador.cookies.get("SESSION");

        assertThat(primeira).isNotEqualTo("PLANTADO");
        assertThat(segunda).isNotEqualTo(primeira);
        navegador.cookies.put("SESSION", primeira);
        assertThat(navegador.estaDentro()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"AAAA", "PLANTADO", "%00", "' OR 1=1", "\"\"", "ação", "00000000-0000-0000-0000-000000000000"})
    void umCookieInventadoESoUmVisitante(String inventado) throws Exception {
        Navegador navegador = new Navegador(porta, "203.0.113.9");
        navegador.cookies.put("SESSION", inventado);

        assertThat(navegador.pedir("GET", "/sessao", null).body()).isEqualTo("{\"entrou\":false}");
        assertThat(navegador.pedir("GET", "/agendamentos/recentes", null).statusCode()).isEqualTo(401);
        assertThat(navegador.entrar(USUARIO, SENHA).statusCode()).isEqualTo(204);
        assertThat(navegador.estaDentro()).isTrue();
    }

    @Test
    void naoDizSeOErroENoUsuarioOuNaSenhaENaoEscreveASenhaNoLog(CapturedOutput saida) throws Exception {
        Navegador navegador = new Navegador(porta, "203.0.113.4");
        HttpResponse<String> senhaErrada = navegador.entrar(USUARIO, "tentativa-errada");
        HttpResponse<String> usuarioErrado = navegador.entrar("outra.pessoa", SENHA);
        navegador.entrar(USUARIO, SENHA);

        assertThat(senhaErrada.statusCode()).isEqualTo(401);
        assertThat(senhaErrada.body()).contains("Usuário ou senha incorretos.").isEqualTo(usuarioErrado.body());
        assertThat(saida.getAll()).doesNotContain(SENHA, "tentativa-errada", USUARIO);
    }

    @Test
    void errosDemaisTravamOLoginDaqueleEnderecoSemTirarQuemJaEntrou() throws Exception {
        Navegador dona = new Navegador(porta, "203.0.113.5");
        dona.entrar(USUARIO, SENHA);
        Navegador curioso = new Navegador(porta, "203.0.113.5");
        for (int i = 0; i < LimiteDeTentativas.MAXIMO_DE_ERROS; i++) {
            assertThat(curioso.entrar(USUARIO, "tentativa " + i).statusCode()).isEqualTo(401);
        }

        HttpResponse<String> travado = curioso.entrar(USUARIO, SENHA);
        assertThat(travado.statusCode()).isEqualTo(429);
        assertThat(travado.headers().firstValue("Retry-After")).isPresent();
        assertThat(travado.body()).contains("Muitas tentativas. Espere 15 minutos e tente de novo.");

        assertThat(dona.estaDentro()).isTrue();
        assertThat(new Navegador(porta, "203.0.113.6").entrar(USUARIO, SENHA).statusCode()).isEqualTo(204);
    }
}
