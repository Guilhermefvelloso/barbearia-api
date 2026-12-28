package br.com.barbearia.dados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import br.com.barbearia.ComoAdministrador;
import br.com.barbearia.comum.Paginas;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

/** Só com as peças desta rota. Sem o login por perto, o Spring criaria um usuário com senha sorteada. */
@WebMvcTest(controllers = DadosController.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class,
        properties = {
                "barbearia.dados.nome= Barbearia do Zé ",
                "barbearia.dados.whatsapp=+55 (21) 99999-1234",
                "barbearia.dados.endereco=",
                "barbearia.dados.instagram=@barbeariadoze"})
@Import({DadosConfig.class, Paginas.class, ComoAdministrador.class})
@ExtendWith(OutputCaptureExtension.class)
class DadosDaBarbeariaTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void mostraSoOQueEstaPreenchido() throws Exception {
        mvc.perform(get("/barbearia")).andExpect(content().json("""
                {"nome": "Barbearia do Zé", "whatsapp": "21999991234", "instagram": "barbeariadoze"}""",
                JsonCompareMode.STRICT));
    }

    /** Lê o arquivo direto, para uma variável de ambiente deste computador não mudar o resultado. */
    @Test
    void oNomeDaBarbeariaEstaNaConfiguracao() throws Exception {
        var configuracao = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml")).getFirst();

        assertThat(configuracao.getProperty("barbearia.dados.nome")).hasToString("Barbearia Quinze");
    }

    @ParameterizedTest
    @CsvSource({
            "(21) 99999-1234,      21999991234",
            "021 99999-1234,       21999991234",
            "5521999991234,        21999991234",
            "+55 55 99999-1234,    55999991234",
            "55 99999-1234,        55999991234",
            "(21) 3333-1234,       2133331234"})
    void aceitaOWhatsAppEscritoDeVariosJeitos(String escrito, String esperado) {
        assertThat(new DadosDaBarbearia(null, escrito, null, null).whatsapp()).isEqualTo(esperado);
    }

    @ParameterizedTest
    @CsvSource({
            "@barbearia.do_ze",
            "barbearia.do_ze",
            "instagram.com/barbearia.do_ze",
            "https://www.instagram.com/barbearia.do_ze/?hl=pt-br"})
    void aceitaOInstagramEscritoDeVariosJeitos(String escrito) {
        assertThat(new DadosDaBarbearia(null, null, null, escrito).instagram()).isEqualTo("barbearia.do_ze");
    }

    @Test
    void naoMostraOQueNaoDaParaUsarEExplicaNoLog(CapturedOutput saida) {
        DadosDaBarbearia dados = new DadosDaBarbearia(" ", "99999-1234", "", "Barbearia do Zé");

        assertThat(dados).isEqualTo(new DadosDaBarbearia(null, null, null, null));
        assertThat(saida.getAll()).contains("WhatsApp da barbearia não vai aparecer", "Instagram da barbearia não vai");
    }
}
