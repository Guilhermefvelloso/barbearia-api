package br.com.barbearia.comum;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Tema claro e escuro: o botão em todas as páginas, sem piscar ao abrir, e cores que dão para ler. */
class TemaTest {

    private static final Path SITE = Path.of("src/main/resources");
    private static final Pattern COR = Pattern.compile("--([a-z-]+): (#[0-9a-f]{3,6});");

    @Test
    void todasAsPaginasTemOBotaoEAplicamOTemaGuardadoAntesDeDesenhar() throws IOException {
        String fundoEscuro = cores("escuro").get("fundo");
        String fundoClaro = cores("claro").get("fundo");

        try (Stream<Path> arquivos = Files.walk(SITE)) {
            List<Path> paginas = arquivos.filter(arquivo -> arquivo.toString().endsWith(".html")).toList();

            assertThat(paginas).hasSize(7).allSatisfy(pagina -> {
                String html = Files.readString(pagina);
                assertThat(html)
                        .containsPattern("<button class=\"tema\"[^>]* data-trocar-tema aria-label=\"[^\"]+\"")
                        .contains("src=\"/js/tema.js\"");
                assertThat(html.indexOf("dataset.tema = 'claro'"))
                        .isPositive()
                        .isLessThan(html.indexOf("rel=\"stylesheet\""));
                // A barra do navegador, no celular, acompanha o fundo da página
                assertThat(html)
                        .contains("<meta name=\"theme-color\" content=\"" + fundoEscuro + "\">")
                        .contains("content = '" + fundoClaro + "'");
            });
        }
    }

    /** O mínimo das regras de acessibilidade para textos. Quem mudar uma cor descobre aqui se ela ficou fraca. */
    @ParameterizedTest
    @ValueSource(strings = {"escuro", "claro"})
    void osTextosTemContrasteParaLer(String tema) throws IOException {
        Map<String, String> cores = cores(tema);

        for (String fundo : List.of("fundo", "laca", "laca-alta", "janela")) {
            for (String texto : List.of("camisa", "camisa-suave", "destaque", "dourado", "erro")) {
                conferir(cores, texto, fundo);
            }
        }
        conferir(cores, "camisa-apagada", "fundo");
        conferir(cores, "camisa-apagada", "laca");
        conferir(cores, "gravado", "chapa");
        conferir(cores, "gravado", "chapa-brilho");
        conferir(cores, "no-bordo", "bordo");
        conferir(cores, "no-bordo", "bordo-vivo");
        // A tira do nome, do preço e do total é escura nos dois temas. Em cima dela, valem os textos do escuro.
        Map<String, String> naTira = cores("escuro");
        naTira.put("tira", cores.get("tira"));
        for (String texto : List.of("camisa", "camisa-suave", "destaque")) {
            conferir(naTira, texto, "tira");
        }
    }

    private void conferir(Map<String, String> cores, String texto, String fundo) {
        double claro = Math.max(brilho(cores.get(texto)), brilho(cores.get(fundo)));
        double escuro = Math.min(brilho(cores.get(texto)), brilho(cores.get(fundo)));
        assertThat((claro + 0.05) / (escuro + 0.05)).as("%s em %s", texto, fundo).isGreaterThanOrEqualTo(4.5);
    }

    /** As cores do base.css. O claro só troca as que mudam, então começa com as do escuro. */
    private Map<String, String> cores(String tema) throws IOException {
        String css = Files.readString(SITE.resolve("static/css/base.css"));
        Map<String, String> cores = new HashMap<>(coresDoBloco(css, ":root, .noite {"));
        if (tema.equals("claro")) {
            cores.putAll(coresDoBloco(css, ":root[data-tema=\"claro\"] {"));
        }
        return cores;
    }

    private Map<String, String> coresDoBloco(String css, String seletor) {
        int inicio = css.indexOf(seletor);
        assertThat(inicio).as(seletor).isNotNegative();
        Map<String, String> cores = new HashMap<>();
        for (MatchResult cor : COR.matcher(css.substring(inicio, css.indexOf('}', inicio))).results().toList()) {
            cores.put(cor.group(1), cor.group(2));
        }
        return cores;
    }

    /** Luminância relativa, como nas regras de acessibilidade da W3C. */
    private double brilho(String cor) {
        String hex = cor.length() == 4 ? cor.replaceAll("([0-9a-f])", "$1$1") : cor;
        double[] pesos = {0.2126, 0.7152, 0.0722};
        double soma = 0;
        for (int i = 0; i < 3; i++) {
            double canal = Integer.parseInt(hex.substring(1 + 2 * i, 3 + 2 * i), 16) / 255.0;
            soma += pesos[i] * (canal <= 0.04045 ? canal / 12.92 : Math.pow((canal + 0.055) / 1.055, 2.4));
        }
        return soma;
    }
}
