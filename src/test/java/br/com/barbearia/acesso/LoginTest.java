package br.com.barbearia.acesso;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import br.com.barbearia.comum.LimiteDeTentativas;
import jakarta.servlet.ServletContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * O login num servidor de verdade, porque é ele quem cria os cookies. É ignorado se o Docker estiver fechado.
 * Os pedidos passam por um proxy de faz de conta, que informa o HTTPS e o endereço de quem pediu.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "barbearia.admin.usuario=dona.da.barbearia",
        "barbearia.admin.senha=" + LoginTest.SENHA,
        "server.forward-headers-strategy=native"})
@Testcontainers(disabledWithoutDocker = true)
@ExtendWith(OutputCaptureExtension.class)
class LoginTest {

    /** Passa dos 72 bytes, o limite de alguns algoritmos. */
    static final String SENHA = "uma frase inventada, com acentuação & símbolos (100%), bem mais comprida que 72 bytes";
    private static final String USUARIO = "dona.da.barbearia";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17");

    @LocalServerPort
    private int porta;

    @Test
    void entraUsaAAreaESai() throws Exception {
        Navegador navegador = new Navegador("203.0.113.1");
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

        String sessao = navegador.cookies.get("JSESSIONID");
        assertThat(navegador.pedir("POST", "/sair", "").statusCode()).isEqualTo(204);
        assertThat(navegador.cookies).doesNotContainKey("JSESSIONID");
        navegador.cookies.put("JSESSIONID", sessao);
        assertThat(navegador.pedir("GET", "/agendamentos/recentes", null).statusCode())
                .as("a sessão antiga não vale mais").isEqualTo(401);
    }

    @Test
    void oCookieDaSessaoEProtegidoESoExigeHttpsQuandoHaHttps() throws Exception {
        Navegador semHttps = new Navegador("203.0.113.2");
        semHttps.entrar(USUARIO, SENHA);
        assertThat(semHttps.recebido("JSESSIONID")).contains("; HttpOnly", "; SameSite=Lax").doesNotContain("Secure");

        Navegador comHttps = new Navegador("203.0.113.2");
        comHttps.protocolo = "https";
        comHttps.entrar(USUARIO, SENHA);
        assertThat(comHttps.recebido("JSESSIONID")).contains("; HttpOnly", "; SameSite=Lax", "; Secure");
        assertThat(comHttps.recebido("XSRF-TOKEN")).contains("; Secure");
    }

    @Test
    void aSessaoAcabaDepoisDeOitoHorasSemUso(@Autowired ServletContext servidor) {
        assertThat(servidor.getSessionTimeout()).isEqualTo(8 * 60);
    }

    /** Senão, alguém poderia plantar uma sessão no navegador da vítima e usá-la depois do login. */
    @Test
    void cadaLoginTrocaOIdDaSessao() throws Exception {
        Navegador navegador = new Navegador("203.0.113.3");
        navegador.cookies.put("JSESSIONID", "PLANTADO");
        navegador.entrar(USUARIO, SENHA);
        String primeira = navegador.cookies.get("JSESSIONID");
        navegador.entrar(USUARIO, SENHA);

        assertThat(primeira).isNotEqualTo("PLANTADO");
        assertThat(navegador.cookies.get("JSESSIONID")).isNotEqualTo(primeira);
    }

    @Test
    void naoDizSeOErroENoUsuarioOuNaSenhaENaoEscreveASenhaNoLog(CapturedOutput saida) throws Exception {
        Navegador navegador = new Navegador("203.0.113.4");
        HttpResponse<String> senhaErrada = navegador.entrar(USUARIO, "tentativa-errada");
        HttpResponse<String> usuarioErrado = navegador.entrar("outra.pessoa", SENHA);
        navegador.entrar(USUARIO, SENHA);

        assertThat(senhaErrada.statusCode()).isEqualTo(401);
        assertThat(senhaErrada.body()).contains("Usuário ou senha incorretos.").isEqualTo(usuarioErrado.body());
        assertThat(saida.getAll()).doesNotContain(SENHA, "tentativa-errada", USUARIO);
    }

    @Test
    void errosDemaisTravamOLoginDaqueleEnderecoSemTirarQuemJaEntrou() throws Exception {
        Navegador dona = new Navegador("203.0.113.5");
        dona.entrar(USUARIO, SENHA);
        Navegador curioso = new Navegador("203.0.113.5");
        for (int i = 0; i < LimiteDeTentativas.MAXIMO_DE_ERROS; i++) {
            assertThat(curioso.entrar(USUARIO, "tentativa " + i).statusCode()).isEqualTo(401);
        }

        HttpResponse<String> travado = curioso.entrar(USUARIO, SENHA);
        assertThat(travado.statusCode()).isEqualTo(429);
        assertThat(travado.headers().firstValue("Retry-After")).isPresent();
        assertThat(travado.body()).contains("Muitas tentativas. Espere 15 minutos e tente de novo.");

        assertThat(dona.pedir("GET", "/agendamentos/recentes", null).statusCode()).isEqualTo(200);
        assertThat(new Navegador("203.0.113.6").entrar(USUARIO, SENHA).statusCode()).isEqualTo(204);
    }

    /** Guarda os cookies e devolve o token no cabeçalho, como o site faz. */
    private class Navegador {

        private final HttpClient http = HttpClient.newHttpClient();
        private final Map<String, String> cookies = new HashMap<>();
        private final String endereco;
        private String protocolo = "http";
        private List<String> recebidos = List.of();

        Navegador(String endereco) {
            this.endereco = endereco;
        }

        HttpResponse<String> entrar(String usuario, String senha) throws Exception {
            if (!cookies.containsKey("XSRF-TOKEN")) {
                pedir("GET", "/entrar.html", null);
            }
            return enviar("POST", "/entrar", "application/x-www-form-urlencoded",
                    "usuario=" + URLEncoder.encode(usuario, UTF_8) + "&senha=" + URLEncoder.encode(senha, UTF_8));
        }

        HttpResponse<String> pedir(String metodo, String caminho, String json) throws Exception {
            return enviar(metodo, caminho, "application/json", json);
        }

        private HttpResponse<String> enviar(String metodo, String caminho, String tipo, String corpo) throws Exception {
            HttpRequest.Builder pedido = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho))
                    .method(metodo, corpo == null ? BodyPublishers.noBody() : BodyPublishers.ofString(corpo))
                    .header("Content-Type", tipo)
                    .header("X-Forwarded-For", endereco)
                    .header("X-Forwarded-Proto", protocolo)
                    .header("X-XSRF-TOKEN", cookies.getOrDefault("XSRF-TOKEN", "nenhum"));
            if (!cookies.isEmpty()) {
                pedido.header("Cookie", cookies.entrySet().stream()
                        .map(cookie -> cookie.getKey() + "=" + cookie.getValue()).collect(Collectors.joining("; ")));
            }
            HttpResponse<String> resposta = http.send(pedido.build(), BodyHandlers.ofString());
            recebidos = resposta.headers().allValues("Set-Cookie");
            recebidos.forEach(this::guardar);
            return resposta;
        }

        private void guardar(String recebido) {
            String[] nomeEValor = recebido.split(";")[0].split("=", 2);
            if (nomeEValor[1].isEmpty()) {
                cookies.remove(nomeEValor[0]);
            } else {
                cookies.put(nomeEValor[0], nomeEValor[1]);
            }
        }

        String recebido(String nome) {
            return recebidos.stream().filter(cookie -> cookie.startsWith(nome + "=")).toList().getLast();
        }
    }
}
