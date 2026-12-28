package br.com.barbearia.aviso;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * Qualquer pessoa escreve o que quiser no campo do nome, e o aviso chega ao celular da barbearia. Só passa o que serve
 * para escrever um nome: nada de linhas falsas, links, outros telefones nem a formatação do WhatsApp (* _ ~ `).
 */
final class NomeNoAviso {

    private static final int MAXIMO = 60;
    private static final Pattern LINK = Pattern.compile(
            "\\S*(?:://|www\\.|\\.\\S*/|@\\S*\\.)\\S*"
                    + "|\\S+\\.(?:com|net|org|br|app|link|site|online|shop|store|club|top|xyz|info|me|ly|io|gg)\\b\\S*",
            Pattern.CASE_INSENSITIVE);
    /** Um ponto só passa no fim da palavra, como em "José P. Lima". No meio, o WhatsApp poderia ver um link. */
    private static final Pattern FORA_DE_UM_NOME = Pattern.compile("[^\\p{L}\\p{M}'’. -]|\\.(?! |$)");
    private static final Pattern SOBRAS_NAS_PONTAS = Pattern.compile("^[ .'’-]+|[ '’-]+$");

    private NomeNoAviso() {
    }

    static String limpar(String nome) {
        // Letras disfarçadas, como as de largura dupla, viram as comuns antes de procurar os links
        String limpo = Normalizer.normalize(nome, Normalizer.Form.NFKC);
        limpo = LINK.matcher(limpo).replaceAll(" ");
        limpo = FORA_DE_UM_NOME.matcher(limpo).replaceAll(" ").replaceAll(" +", " ");
        limpo = SOBRAS_NAS_PONTAS.matcher(limpo).replaceAll("");
        if (limpo.isEmpty()) {
            return "não informado";
        }
        return limpo.length() <= MAXIMO ? limpo : limpo.substring(0, MAXIMO).strip() + "…";
    }
}
