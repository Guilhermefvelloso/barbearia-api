package br.com.barbearia.agendamento;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CodigoTest {

    @Test
    void sorteiaCodigosLegiveisESemRepetir() {
        List<String> codigos = Stream.generate(Codigo::sortear).limit(10_000).toList();

        assertThat(codigos).doesNotHaveDuplicates()
                .allMatch(codigo -> codigo.matches("[2-9A-HJKMNP-TV-Z]{5}-[2-9A-HJKMNP-TV-Z]{5}"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ABCDEFGHJK", "abcde-fghjk", " abcde fghjk ", "ABCD-EFGH-JK"})
    void aceitaOJeitoQueAPessoaDigitar(String digitado) {
        assertThat(Codigo.resumir(digitado)).isEqualTo(Codigo.resumir("ABCDE-FGHJK"));
    }

    @Test
    void oResumoMudaComOCodigoENaoMostraNada() {
        assertThat(Codigo.resumir("ABCDE-FGHJK")).matches("[0-9a-f]{64}")
                .isNotEqualTo(Codigo.resumir("ABCDE-FGHJM"));
    }
}
