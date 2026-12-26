package br.com.barbearia.dados;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Vem do application.yml. O que está vazio, ou não dá para usar, fica nulo e não aparece no site. */
@ConfigurationProperties("barbearia.dados")
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DadosDaBarbearia(
        @Schema(example = "Barbearia do Zé") String nome,
        @Schema(description = "DDD e número, só com dígitos", example = "21999991234") String whatsapp,
        @Schema(example = "Rua das Flores, 10, Centro") String endereco,
        @Schema(description = "O usuário, sem o @", example = "barbeariadoze") String instagram) {

    private static final Logger LOG = LoggerFactory.getLogger(DadosDaBarbearia.class);

    public DadosDaBarbearia {
        nome = texto(nome);
        whatsapp = numero(texto(whatsapp));
        endereco = texto(endereco);
        instagram = usuario(texto(instagram));
    }

    private static String texto(String valor) {
        return valor == null || valor.isBlank() ? null : valor.strip();
    }

    /** Aceita também o número com 0 ou +55 na frente. */
    private static String numero(String valor) {
        return valor == null ? null : conferir(
                valor.replaceAll("\\D", "").replaceFirst("^(55|0)(?=\\d{10,11}$)", ""), "\\d{10,11}",
                "O WhatsApp da barbearia não vai aparecer no site: use DDD e número, como (21) 99999-1234.");
    }

    /** Aceita também o endereço do perfil, como instagram.com/barbeariadoze. */
    private static String usuario(String valor) {
        return valor == null ? null : conferir(
                valor.replaceFirst("^(https?://)?(www\\.)?instagram\\.com/", "").replaceFirst("^@", "")
                        .replaceFirst("[/?].*$", ""), "[\\w.]{1,30}",
                "O Instagram da barbearia não vai aparecer no site: use o usuário, como @barbeariadoze.");
    }

    private static String conferir(String valor, String formato, String aviso) {
        if (valor.matches(formato)) {
            return valor;
        }
        LOG.warn(aviso);
        return null;
    }
}
