package br.com.barbearia.comum;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import br.com.barbearia.dados.DadosDaBarbearia;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.resource.ResourceTransformer;
import org.springframework.web.servlet.resource.ResourceTransformerChain;
import org.springframework.web.servlet.resource.TransformedResource;
import org.springframework.web.util.HtmlUtils;

/** Escreve o nome da barbearia nas páginas antes de enviar. Assim, a aba e o topo já abrem com o nome certo. */
@Component
public class Paginas implements ResourceTransformer {

    private static final String LUGAR_DO_NOME = "{{barbearia}}";
    /** Fica fora da pasta static, para não abrir como uma página comum, com status 200. */
    private static final Resource NAO_ENCONTRADA = new ClassPathResource("paginas/404.html");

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
                ? new TransformedResource(pronto, preencher(pronto).getBytes(StandardCharsets.UTF_8))
                : pronto;
    }

    public String naoEncontrada() {
        try {
            return preencher(NAO_ENCONTRADA);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private String preencher(Resource pagina) throws IOException {
        return pagina.getContentAsString(StandardCharsets.UTF_8).replace(LUGAR_DO_NOME, nome);
    }
}
