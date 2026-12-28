package br.com.barbearia.comum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import br.com.barbearia.servico.Desenho;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** As regras que rodam no navegador, testadas com o Node. Ele não é uma dependência: sem ele, estes testes são pulados. */
class RegrasDoSiteTest {

    private static final int NODE_MAIS_ANTIGO = 22;

    @BeforeAll
    static void soComONode() {
        assumeTrue(versaoDoNode() >= NODE_MAIS_ANTIGO, "Node " + NODE_MAIS_ANTIGO + " ou mais novo não encontrado");
    }

    @Test
    void passamNosTestesDoSite() throws IOException, InterruptedException {
        Resposta resposta = rodar("--test", "src/test/js/regras.test.js");

        assertThat(resposta.saiu()).as(resposta.texto()).isZero();
    }

    /** O site esconde os serviços que não podem ir juntos, e o servidor recusa. Os dois precisam concordar em cada par. */
    @Test
    void escondemOsMesmosServicosQueOServidorRecusa() throws IOException, InterruptedException {
        String regras = Path.of("src/main/resources/static/js/regras.js").toUri().toString();
        String desenhos = Arrays.stream(Desenho.values()).map(desenho -> "'" + desenho + "'")
                .collect(Collectors.joining(","));
        Resposta resposta = rodar("--input-type=module", "--eval", """
                const { combinam } = await import('%s');
                const desenhos = [%s];
                for (const um of desenhos) for (const outro of desenhos) {
                  if (!combinam({ desenho: um }, { desenho: outro })) console.log(um + ' ' + outro);
                }
                """.formatted(regras, desenhos));

        List<String> recusados = Arrays.stream(Desenho.values())
                .flatMap(um -> Arrays.stream(Desenho.values())
                        .filter(outro -> um.jaInclui(outro) || outro.jaInclui(um))
                        .map(outro -> um + " " + outro))
                .toList();
        assertThat(resposta.saiu()).as(resposta.texto()).isZero();
        assertThat(resposta.texto().lines()).containsExactlyElementsOf(recusados).isNotEmpty();
    }

    private static int versaoDoNode() {
        try {
            return Integer.parseInt(rodar("--version").texto().strip().replaceAll("^v(\\d+).*", "$1"));
        } catch (IOException | InterruptedException | NumberFormatException semNode) {
            return 0;
        }
    }

    private static Resposta rodar(String... argumentos) throws IOException, InterruptedException {
        Process node = new ProcessBuilder(Stream.concat(Stream.of("node"), Stream.of(argumentos)).toList())
                .redirectErrorStream(true)
                .start();
        String texto = new String(node.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        return new Resposta(node.waitFor(), texto);
    }

    private record Resposta(int saiu, String texto) {
    }
}
