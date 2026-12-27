package br.com.barbearia.comum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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

    @Test
    void oNavegadorSoBaixaDeNovoOArquivoQueMudou() throws Exception {
        publicar("cor: preta", DATA_NO_JAR);
        String versao = pedir("").getHeader("ETag");
        assertThat(versao).isNotBlank();

        publicar("cor: preta", Instant.now());
        assertThat(pedir(versao).getStatus()).isEqualTo(304);

        publicar("cor: clara", DATA_NO_JAR);
        MockHttpServletResponse nova = pedir(versao);
        assertThat(nova.getStatus()).isEqualTo(200);
        assertThat(nova.getContentAsString()).isEqualTo("cor: clara");
    }

    private void publicar(String conteudo, Instant data) throws Exception {
        Path arquivo = Files.writeString(site.resolve("site.css"), conteudo);
        Files.setLastModifiedTime(arquivo, FileTime.from(data));
    }

    private MockHttpServletResponse pedir(String versaoGuardada) {
        AtomicReference<MockHttpServletResponse> resposta = new AtomicReference<>();
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(WebMvcAutoConfiguration.class))
                .withUserConfiguration(SiteConfig.class)
                .withPropertyValues("spring.web.resources.static-locations=" + site.toUri())
                .run(api -> resposta.set(MockMvcBuilders.webAppContextSetup(api).build()
                        .perform(get("/site.css").header("If-None-Match", versaoGuardada)).andReturn().getResponse()));
        return resposta.get();
    }
}
