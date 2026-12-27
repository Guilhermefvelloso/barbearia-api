package br.com.barbearia;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** A Vercel recusa respostas com mais de 4,5 MB. As listas da API têm os próprios limites, testados com cada uma. */
public class TamanhoDasRespostasTest {

    public static final int LIMITE_DA_VERCEL = 4_500_000;

    @Test
    void nenhumArquivoDoSitePassaDoLimite() throws Exception {
        try (Stream<Path> arquivos = Files.walk(Path.of("src/main/resources/static"))) {
            List<Path> todos = arquivos.filter(Files::isRegularFile).toList();

            assertThat(todos).hasSizeGreaterThan(20).allSatisfy(arquivo ->
                    assertThat(Files.size(arquivo)).as(arquivo.toString()).isLessThan(LIMITE_DA_VERCEL));
        }
    }
}
