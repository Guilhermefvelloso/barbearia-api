package br.com.barbearia.comum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import br.com.barbearia.barbeiro.Barbeiro;
import br.com.barbearia.barbeiro.DiaDaSemana;
import br.com.barbearia.servico.Desenho;
import br.com.barbearia.servico.Servico;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** As regras que rodam no navegador, testadas com o Node. Ele não é uma dependência: sem ele, estes testes são pulados. */
class RegrasDoSiteTest {

    private static final int NODE_MAIS_ANTIGO = 22;
    private static final String REGRAS = Path.of("src/main/resources/static/js/regras.js").toUri().toString();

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
        String desenhos = Arrays.stream(Desenho.values()).map(desenho -> "'" + desenho + "'")
                .collect(Collectors.joining(","));
        Resposta resposta = rodar("--input-type=module", "--eval", """
                const { combinam } = await import('%s');
                const desenhos = [%s];
                for (const um of desenhos) for (const outro of desenhos) {
                  if (!combinam({ desenho: um }, { desenho: outro })) console.log(um + ' ' + outro);
                }
                """.formatted(REGRAS, desenhos));

        List<String> recusados = Arrays.stream(Desenho.values())
                .flatMap(um -> Arrays.stream(Desenho.values())
                        .filter(outro -> um.jaInclui(outro) || outro.jaInclui(um)
                                || um.ehDeCabelo() && outro.ehDeCabelo())
                        .map(outro -> um + " " + outro))
                .toList();
        assertThat(resposta.saiu()).as(resposta.texto()).isZero();
        assertThat(resposta.texto().lines()).containsExactlyElementsOf(recusados).isNotEmpty();
    }

    /** Cadastros mostra o combo como incluído antes de enviar. O servidor precisa decidir igual para cada conjunto. */
    @Test
    void oSiteEOServidorConcordamSobreQuemFazOCombo() throws IOException, InterruptedException {
        Servico combo = new Servico("Corte e barba", 45, BigDecimal.TEN, Desenho.CORTE_E_BARBA);
        List<Desenho> outros = Arrays.stream(Desenho.values()).filter(um -> um != Desenho.CORTE_E_BARBA).toList();
        StringBuilder noServidor = new StringBuilder();
        for (int escolhidos = 0; escolhidos < 1 << outros.size(); escolhidos++) {
            int marcados = escolhidos;
            Set<Servico> servicos = outros.stream().filter(um -> (marcados >> outros.indexOf(um) & 1) == 1)
                    .map(um -> new Servico(um.name(), 30, BigDecimal.TEN, um)).collect(Collectors.toSet());
            noServidor.append(new Barbeiro("Carlos", LocalTime.of(9, 0), LocalTime.of(18, 0),
                    EnumSet.allOf(DiaDaSemana.class), servicos).faz(combo) ? "1" : "0");
        }

        Resposta resposta = rodar("--input-type=module", "--eval", """
                const { fazOsDois } = await import('%s');
                const outros = [%s];
                console.log(Array.from({ length: 1 << outros.length }, (_, marcados) =>
                  Number(fazOsDois(outros.filter((_, i) => marcados >> i & 1).map((desenho) => ({ desenho }))))).join(''));
                """.formatted(REGRAS, outros.stream().map(um -> "'" + um + "'").collect(Collectors.joining(","))));

        assertThat(noServidor.toString()).contains("0", "1");
        assertThat(resposta.texto().strip()).isEqualTo(noServidor.toString());
    }

    /** Em centavos: abaixo, igual e acima de um corte de R$ 30,10 mais uma barba de R$ 15,20. */
    @ParameterizedTest
    @CsvSource({"40.00, true", "45.29, true", "45.30, true", "45.31, true", "45.29, false"})
    void oSiteEOServidorConcordamSobreQuandoHaCombo(String preco, boolean marcouOCombo)
            throws IOException, InterruptedException {
        Servico corte = new Servico("Corte", 30, new BigDecimal("30.10"), Desenho.CORTE);
        Servico barba = new Servico("Barba", 20, new BigDecimal("15.20"), Desenho.BARBA);
        Servico combo = new Servico("Corte e barba", 45, new BigDecimal(preco), Desenho.CORTE_E_BARBA);
        Barbeiro barbeiro = new Barbeiro("Carlos", LocalTime.of(9, 0), LocalTime.of(18, 0),
                EnumSet.allOf(DiaDaSemana.class), marcouOCombo ? Set.of(corte, barba, combo) : Set.of(corte, barba));

        Resposta resposta = rodar("--input-type=module", "--eval", """
                const { podemIrJuntos } = await import('%s');
                const [corte, barba, combo] = [
                  { id: 1, desenho: 'CORTE', preco: 30.10 },
                  { id: 2, desenho: 'BARBA', preco: 15.20 },
                  { id: 3, desenho: 'CORTE_E_BARBA', preco: %s },
                ];
                const barbeiros = [{ servicos: %s ? [corte, barba, combo] : [corte, barba] }]; // como vem da API
                console.log(podemIrJuntos(corte, barba, { servicos: [corte, barba, combo], barbeiros }));
                """.formatted(REGRAS, preco, barbeiro.faz(combo)));

        boolean oServidorAceita = barbeiro.comboPorMenosDe(corte.getPreco().add(barba.getPreco()), List.of(combo)).isEmpty();
        assertThat(resposta.texto().strip()).isEqualTo(String.valueOf(oServidorAceita));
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
