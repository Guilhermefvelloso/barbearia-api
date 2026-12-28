package br.com.barbearia.servico;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class DesenhoTest {

    @ParameterizedTest
    @EnumSource(Desenho.class)
    void soCorteEBarbaJaIncluiOutros(Desenho desenho) {
        Desenho[] incluidos = desenho == Desenho.CORTE_E_BARBA
                ? new Desenho[] {Desenho.CORTE, Desenho.BARBA} : new Desenho[0];

        assertThat(Arrays.stream(Desenho.values()).filter(desenho::jaInclui)).containsExactly(incluidos);
    }

    @Test
    void corteCorteEBarbaNevouELuzesSaoAsEscolhasDeCabelo() {
        assertThat(Desenho.values()).filteredOn(Desenho::ehDeCabelo)
                .containsExactly(Desenho.CORTE, Desenho.CORTE_E_BARBA, Desenho.NEVOU, Desenho.LUZES);
    }

    /** O site acha os arquivos pelo nome do tipo. Uma foto pesada deixaria a página lenta no celular. */
    @ParameterizedTest
    @EnumSource(Desenho.class)
    void cadaTipoTemODesenhoEAFotoNosDoisTamanhos(Desenho desenho) throws Exception {
        Path imagens = Path.of("src/main/resources/static/img");
        String nome = desenho.name().toLowerCase().replace('_', '-');

        assertThat(imagens.resolve("servicos/" + nome + ".svg")).exists();
        for (String foto : List.of(nome + ".jpg", nome + "-celular.jpg")) {
            Path arquivo = imagens.resolve("fotos/" + foto);
            assertThat(ImageIO.read(arquivo.toFile())).as("%s precisa abrir como imagem", foto).isNotNull();
            assertThat(Files.size(arquivo)).as("%s precisa ter até 250 KB", foto).isLessThanOrEqualTo(250 * 1024);
            assertThat(Path.of("CREDITOS.md")).as("%s precisa do crédito", foto).content().contains("`" + foto + "`");
        }
    }
}
