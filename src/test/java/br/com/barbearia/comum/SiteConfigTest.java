package br.com.barbearia.comum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import br.com.barbearia.dados.DadosDaBarbearia;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Cada pedido vai para uma API recém-ligada, como depois de publicar uma versão nova do site. */
class SiteConfigTest {

    private static final Instant DATA_NO_JAR = Instant.parse("1980-02-01T00:00:00Z");

    @TempDir
    private Path site;

    private String nome = "Barbearia Quinze";

    @Test
    void oNavegadorSoBaixaDeNovoOArquivoQueMudou() throws Exception {
        publicar("site.css", "cor: preta", DATA_NO_JAR);
        String versao = pedir("/site.css", "").getHeader("ETag");
        assertThat(versao).isNotBlank();

        publicar("site.css", "cor: preta", Instant.now());
        assertThat(pedir("/site.css", versao).getStatus()).isEqualTo(304);

        publicar("site.css", "cor: clara", DATA_NO_JAR);
        MockHttpServletResponse nova = pedir("/site.css", versao);
        assertThat(nova.getStatus()).isEqualTo(200);
        assertThat(nova.getContentAsString()).isEqualTo("cor: clara");
    }

    /** O nome também conta: ao trocá-lo na configuração, a página guardada no navegador deixa de valer. */
    @Test
    void aPaginaJaSaiComONomeDaBarbearia() throws Exception {
        publicar("pagina.html", "<title>Início | {{barbearia}}</title><b>{{barbearia}}</b>", DATA_NO_JAR);

        MockHttpServletResponse pagina = pedir("/pagina.html", "");
        assertThat(pagina.getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo("<title>Início | Barbearia Quinze</title><b>Barbearia Quinze</b>");
        assertThat(pagina.getContentType()).startsWith("text/html");
        assertThat(pagina.getContentLength()).isEqualTo(pagina.getContentAsByteArray().length);
        assertThat(pedir("/pagina.html", pagina.getHeader("ETag")).getStatus()).isEqualTo(304);

        nome = "Barbearia do Zé";
        MockHttpServletResponse outra = pedir("/pagina.html", pagina.getHeader("ETag"));
        assertThat(outra.getStatus()).isEqualTo(200);
        assertThat(outra.getContentAsString(StandardCharsets.UTF_8)).contains("<b>Barbearia do Zé</b>");
    }

    /** No celular, cada arquivo pedido à parte atrasaria o primeiro desenho da página. */
    @Test
    void oCssEAFonteVaoDentroDaPagina() throws Exception {
        publicar("fontes/letra.ttf", "letra", DATA_NO_JAR);
        publicar("css/site.css", """
                /* Títulos */
                @font-face { src: url("/fontes/letra.ttf"); }
                b::after { content: "\\201C$1"; }""", DATA_NO_JAR);
        publicar("pagina.html", """
                <link rel="stylesheet" href="/css/site.css"><b>{{barbearia}}</b>""", DATA_NO_JAR);

        MockHttpServletResponse pagina = pedir("/pagina.html", "");
        assertThat(pagina.getContentAsString(StandardCharsets.UTF_8)).isEqualTo("""
                <style>@font-face { src: url("data:font/ttf;base64,bGV0cmE="); }
                b::after { content: "\\201C$1"; }</style><b>Barbearia Quinze</b>""");

        // Mudou só o CSS: a página guardada no navegador deixa de valer
        publicar("css/site.css", "b { color: red; }", DATA_NO_JAR);
        MockHttpServletResponse nova = pedir("/pagina.html", pagina.getHeader("ETag"));
        assertThat(nova.getStatus()).isEqualTo(200);
        assertThat(nova.getContentAsString(StandardCharsets.UTF_8)).startsWith("<style>b { color: red; }</style>");
    }

    @ParameterizedTest
    @CsvSource(value = {"nulo | Barbearia", "Corte & Cia <b> | Corte &amp; Cia &lt;b&gt;", "D'Ávila \"15\" | D&#39;Ávila &quot;15&quot;"},
            delimiter = '|', nullValues = "nulo")
    void oNomeEntraNaPaginaComoTexto(String configurado, String naPagina) throws Exception {
        nome = configurado;
        publicar("pagina.html", "<title>{{barbearia}}</title>", DATA_NO_JAR);

        assertThat(pedir("/pagina.html", "").getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo("<title>" + naPagina + "</title>");
    }

    /** Sem isto, a aba abriria com outro nome e trocaria depois. */
    @Test
    void todasAsPaginasTrazemONomeNoTituloENoTopo() throws Exception {
        try (Stream<Path> arquivos = Files.walk(Path.of("src/main/resources"))) {
            List<Path> paginas = arquivos.filter(arquivo -> arquivo.toString().endsWith(".html")).toList();

            assertThat(paginas).hasSize(7).allSatisfy(pagina -> assertThat(Files.readString(pagina))
                    .containsPattern("<title>[^<]*\\{\\{barbearia}}[^<]*</title>")
                    .containsPattern("class=\"marca\"[^>]*>.*<span>\\{\\{barbearia}}</span>"));
        }
    }

    /** O texto continua na página mesmo quando o celular só mostra o desenho, para os leitores de tela. */
    @Test
    void todasAsPaginasTemNoTopoAAreaDaBarbeariaParaQuemNaoEntrouESairParaQuemEntrou() throws Exception {
        try (Stream<Path> arquivos = Files.walk(Path.of("src/main/resources"))) {
            List<Path> paginas = arquivos.filter(arquivo -> arquivo.toString().endsWith(".html")).toList();

            assertThat(paginas).hasSize(7).allSatisfy(pagina -> {
                String html = Files.readString(pagina);
                String topo = html.substring(html.indexOf("<header"), html.indexOf("</header>"));
                assertThat(topo)
                        .containsPattern("<a class=\"so-visita area\" href=\"/agenda.html\"[^>]*>(?s:.)*?"
                                + "<svg [^>]*aria-hidden=\"true\">.*</svg>\\s*<span>Área da barbearia</span>\\s*</a>")
                        .contains("<button class=\"so-area\" type=\"button\" data-sair>Sair</button>")
                        .contains("<a class=\"botao\" href=\"/agendar.html\"");
            });
        }
    }

    /** O tempo de cada serviço é assunto da barbearia, em Cadastros e na Agenda. */
    @Test
    void asPaginasDoClienteNaoMostramDuracao() throws Exception {
        for (String arquivo : List.of("index.html", "agendar.html", "meu-horario.html", "js/inicio.js", "js/agendar.js",
                "js/horario.js", "js/meu-horario.js")) {
            assertThat(Files.readString(Path.of("src/main/resources/static", arquivo))).as(arquivo)
                    .doesNotContainIgnoringCase("duracao").doesNotContainPattern("\\d+ (min|h)\\b|minutos</");
        }
    }

    private void publicar(String arquivo, String conteudo, Instant data) throws Exception {
        Path destino = site.resolve(arquivo);
        Files.createDirectories(destino.getParent());
        Files.setLastModifiedTime(Files.writeString(destino, conteudo), FileTime.from(data));
    }

    private MockHttpServletResponse pedir(String caminho, String versaoGuardada) {
        AtomicReference<MockHttpServletResponse> resposta = new AtomicReference<>();
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(WebMvcAutoConfiguration.class))
                .withUserConfiguration(SiteConfig.class)
                .withBean(Paginas.class, () -> new Paginas(new DadosDaBarbearia(nome, null, null, null)))
                .withPropertyValues("spring.web.resources.static-locations=" + site.toUri())
                .run(api -> resposta.set(MockMvcBuilders.webAppContextSetup(api).build()
                        .perform(get(caminho).header("If-None-Match", versaoGuardada)).andReturn().getResponse()));
        return resposta.get();
    }
}
