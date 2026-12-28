package br.com.barbearia.comum;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.webmvc.autoconfigure.ResourceHandlerRegistrationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.Resource;
import org.springframework.util.DigestUtils;
import org.springframework.web.servlet.resource.TransformedResource;

/**
 * O navegador guarda os arquivos do site e pergunta se eles mudaram. Quem responde é o conteúdo (ETag), porque dentro
 * do jar todos têm a mesma data, e uma versão nova do site passaria por antiga.
 */
@Configuration
class SiteConfig {

    private final Map<String, String> versoes = new ConcurrentHashMap<>();

    /** O Spring Boot só aceita um ajuste destes. O dele, que é o que o Primary substitui, serve a bibliotecas de fora. */
    @Bean
    @Primary
    ResourceHandlerRegistrationCustomizer versaoPeloConteudo(Paginas paginas) {
        return arquivos -> arquivos.setUseLastModified(false).setEtagGenerator(this::versaoDe)
                .resourceChain(false).addTransformer(paginas);
    }

    /** Com a data na chave, um arquivo alterado enquanto a API roda no computador também ganha outra versão. */
    private String versaoDe(Resource arquivo) {
        if (arquivo instanceof TransformedResource pagina) {
            return resumir(pagina); // Já vem pronta na memória, com o nome da barbearia
        }
        try {
            return versoes.computeIfAbsent(arquivo.getURL() + " " + arquivo.lastModified(), chave -> resumir(arquivo));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static String resumir(Resource arquivo) {
        try (InputStream conteudo = arquivo.getInputStream()) {
            return DigestUtils.md5DigestAsHex(conteudo);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
