package br.com.barbearia.comum;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import br.com.barbearia.dados.DadosDaBarbearia;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.resource.ResourceTransformer;
import org.springframework.web.servlet.resource.ResourceTransformerChain;
import org.springframework.web.servlet.resource.TransformedResource;
import org.springframework.web.util.HtmlUtils;

/**
 * Completa as páginas antes de enviar. O nome da barbearia vai escrito, para a aba e o topo já abrirem com o nome certo.
 * O CSS e a fonte dos títulos vão dentro da página, porque no celular cada pedido a mais atrasa o primeiro desenho.
 */
@Component
public class Paginas implements ResourceTransformer {

    private static final String LUGAR_DO_NOME = "{{barbearia}}";
    private static final Pattern FOLHA_DE_ESTILO = Pattern.compile("<link rel=\"stylesheet\" href=\"/(css/[^\"]+)\">");
    private static final Pattern FONTE = Pattern.compile("url\\(\"/(fontes/[^\"]+)\"\\)");
    private static final Pattern COMENTARIO = Pattern.compile("/\\*.*?\\*/\\s*", Pattern.DOTALL);
    /** Fica fora da pasta static, para não abrir como uma página comum, com status 200. */
    private static final Resource NAO_ENCONTRADA = new ClassPathResource("paginas/404.html");
    private static final Resource SITE = new ClassPathResource("static/");

    private final String nome;

    public Paginas(DadosDaBarbearia dados) {
        this.nome = HtmlUtils.htmlEscape(dados.nome() == null ? "Barbearia" : dados.nome(), "UTF-8");
    }

    @Override
    public Resource transform(HttpServletRequest pedido, Resource arquivo, ResourceTransformerChain corrente)
            throws IOException {
        Resource pronto = corrente.transform(pedido, arquivo);
        String nomeDoArquivo = pronto.getFilename();
        return nomeDoArquivo != null && nomeDoArquivo.endsWith(".html")
                // As páginas ficam na raiz do site, e é a partir dela que o CSS é achado
                ? new TransformedResource(pronto, completar(pronto, arquivo).getBytes(StandardCharsets.UTF_8))
                : pronto;
    }

    public String naoEncontrada() {
        try {
            return completar(NAO_ENCONTRADA, SITE);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private String completar(Resource pagina, Resource raiz) throws IOException {
        String html = pagina.getContentAsString(StandardCharsets.UTF_8).replace(LUGAR_DO_NOME, nome);
        return trocar(FOLHA_DE_ESTILO, html, folha -> "<style>" + estilo(raiz, folha) + "</style>");
    }

    private static String estilo(Resource raiz, String folha) {
        String css = COMENTARIO.matcher(new String(ler(raiz, folha), StandardCharsets.UTF_8)).replaceAll("");
        return trocar(FONTE, css, fonte ->
                "url(\"data:font/ttf;base64," + Base64.getEncoder().encodeToString(ler(raiz, fonte)) + "\")");
    }

    /** Troca cada endereço achado pelo que ele aponta. */
    private static String trocar(Pattern endereco, String texto, UnaryOperator<String> conteudo) {
        return endereco.matcher(texto)
                .replaceAll(achado -> Matcher.quoteReplacement(conteudo.apply(achado.group(1))));
    }

    private static byte[] ler(Resource raiz, String caminho) {
        try {
            return raiz.createRelative(caminho).getContentAsByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
