package br.com.barbearia.acesso;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.barbearia.BarbeariaApplication;
import br.com.barbearia.comum.LimiteDeTentativas;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Duas cópias da API no mesmo banco, como numa hospedagem que liga e desliga instâncias sozinha: cada pedido pode cair
 * em qualquer uma. É ignorado se o Docker estiver fechado.
 */
@Testcontainers(disabledWithoutDocker = true)
class DuasInstanciasTest {

    private static final String USUARIO = "dona";
    private static final String SENHA = "uma frase inventada";

    @Container
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17");

    private static ConfigurableApplicationContext primeira;
    private static ConfigurableApplicationContext segunda;

    @BeforeAll
    static void ligar() {
        primeira = ligar(USUARIO, SENHA);
        segunda = ligar(USUARIO, SENHA);
    }

    @AfterAll
    static void desligar() {
        primeira.close();
        segunda.close();
    }

    @Test
    void quemEntraEmUmaContinuaNaOutraESairValeParaAsDuas() throws Exception {
        Navegador navegador = new Navegador(porta(primeira), "203.0.113.1");
        assertThat(navegador.entrar(USUARIO, SENHA).statusCode()).isEqualTo(204);

        navegador.porta = porta(segunda);
        assertThat(navegador.estaDentro()).isTrue();
        String cliente = "{\"nome\": \"Maria\", \"telefone\": \"21988887777\"}";
        assertThat(navegador.pedir("POST", "/clientes", cliente).statusCode()).isEqualTo(201);

        String sessao = navegador.cookies.get("SESSION");
        assertThat(navegador.pedir("POST", "/sair", "").statusCode()).isEqualTo(204);
        navegador.cookies.put("SESSION", sessao);
        navegador.porta = porta(primeira);
        assertThat(navegador.estaDentro()).isFalse();
    }

    @Test
    void osErrosDasDuasContamJuntos() throws Exception {
        Navegador curioso = new Navegador(porta(primeira), "203.0.113.2");
        for (int i = 0; i < LimiteDeTentativas.MAXIMO_DE_ERROS; i++) {
            curioso.porta = porta(i % 2 == 0 ? primeira : segunda);
            assertThat(curioso.entrar(USUARIO, "tentativa " + i).statusCode()).isEqualTo(401);
        }

        assertThat(curioso.entrar(USUARIO, SENHA).statusCode()).isEqualTo(429);
        curioso.porta = porta(primeira);
        assertThat(curioso.entrar(USUARIO, SENHA).statusCode()).isEqualTo(429);
    }

    /** Uma instância nova faz o papel da API reiniciada. */
    @Test
    void oLoginContinuaDepoisDeReiniciarMasNaoComOutraSenhaOuOutroUsuario() throws Exception {
        for (String[] mudanca : new String[][] {{USUARIO, "outra frase"}, {"outra.pessoa", SENHA}, {USUARIO, ""}}) {
            Navegador navegador = new Navegador(porta(primeira), "203.0.113.3");
            navegador.entrar(USUARIO, SENHA);
            navegador.porta = porta(segunda);
            assertThat(navegador.estaDentro()).isTrue();

            try (ConfigurableApplicationContext mudada = ligar(mudanca[0], mudanca[1])) {
                navegador.porta = porta(mudada);
                assertThat(navegador.estaDentro()).as(String.join(" / ", mudanca)).isFalse();
            }
            navegador.porta = porta(primeira);
            assertThat(navegador.estaDentro()).as("a sessão foi encerrada de vez").isFalse();
        }
    }

    private static ConfigurableApplicationContext ligar(String usuario, String senha) {
        return new SpringApplicationBuilder(BarbeariaApplication.class).run(
                "--server.port=0",
                "--server.forward-headers-strategy=native",
                "--spring.datasource.url=" + BANCO.getJdbcUrl(),
                "--spring.datasource.username=" + BANCO.getUsername(),
                "--spring.datasource.password=" + BANCO.getPassword(),
                "--barbearia.admin.usuario=" + usuario,
                "--barbearia.admin.senha=" + senha);
    }

    private static int porta(ConfigurableApplicationContext instancia) {
        return instancia.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
    }
}
