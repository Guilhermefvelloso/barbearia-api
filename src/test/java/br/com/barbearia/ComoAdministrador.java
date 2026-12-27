package br.com.barbearia;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;

/** Todo pedido do MockMvc sai com login e com o token contra CSRF. O acesso em si é testado em RotasTest e LoginTest. */
@TestConfiguration
public class ComoAdministrador {

    @Bean
    MockMvcBuilderCustomizer comLogin() {
        return mvc -> mvc.defaultRequest(get("/").with(user("admin")).with(csrf()));
    }
}
