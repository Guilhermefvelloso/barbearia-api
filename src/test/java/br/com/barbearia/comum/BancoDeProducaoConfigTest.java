package br.com.barbearia.comum;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class BancoDeProducaoConfigTest {

    private final ApplicationContextRunner api = new ApplicationContextRunner()
            .withUserConfiguration(BancoDeProducaoConfig.class)
            .withPropertyValues("PGHOST=banco.exemplo", "PGDATABASE=", "PGUSER=dona", "PGPASSWORD=");

    @Test
    void emProducaoNaoLigaSemOBancoEDizOQueFalta() {
        api.withPropertyValues("spring.profiles.active=producao").run(contexto ->
                assertThat(contexto).getFailure().rootCause()
                        .hasMessage("Faltam variáveis de ambiente do banco: PGDATABASE, PGPASSWORD"));
    }

    @Test
    void noComputadorEssasVariaveisNaoFazemFalta() {
        api.run(contexto -> assertThat(contexto).hasNotFailed());
    }
}
