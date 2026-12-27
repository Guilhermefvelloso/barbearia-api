package br.com.barbearia.comum;

import java.util.List;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/** Em produção, o banco vem só das variáveis de ambiente. Se faltar uma, a API não liga e o log diz qual é. */
@Configuration
@Profile("producao")
class BancoDeProducaoConfig {

    private static final List<String> OBRIGATORIAS = List.of("PGHOST", "PGDATABASE", "PGUSER", "PGPASSWORD");

    /** Este tipo de bean roda antes de todos os outros, então a conferência vem antes de qualquer conexão. */
    @Bean
    static BeanFactoryPostProcessor conferirVariaveisDoBanco(Environment ambiente) {
        List<String> faltam = OBRIGATORIAS.stream()
                .filter(nome -> !StringUtils.hasText(ambiente.getProperty(nome))).toList();
        if (!faltam.isEmpty()) {
            throw new IllegalStateException("Faltam variáveis de ambiente do banco: " + String.join(", ", faltam));
        }
        return beans -> { };
    }
}
