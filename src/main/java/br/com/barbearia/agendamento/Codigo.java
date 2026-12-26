package br.com.barbearia.agendamento;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.stream.Collectors;

/** O código que o cliente recebe ao agendar, para ver e cancelar o próprio horário. */
final class Codigo {

    // Sem 0, O, 1, I, L e U, que se confundem na leitura
    private static final String SIMBOLOS = "23456789ABCDEFGHJKMNPQRSTVWXYZ";
    private static final int METADE = 5;
    private static final SecureRandom SORTEIO = new SecureRandom();

    private Codigo() {
    }

    /** São 30 símbolos em 10 posições: quase 600 trilhões de códigos. O hífen só facilita a leitura. */
    static String sortear() {
        return sortearMetade() + "-" + sortearMetade();
    }

    /** O banco guarda só este resumo. Maiúsculas, espaços e hífens não fazem diferença para quem digita. */
    static String resumir(String codigo) {
        String limpo = codigo.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(limpo.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Todo Java tem SHA-256", ex);
        }
    }

    private static String sortearMetade() {
        return SORTEIO.ints(METADE, 0, SIMBOLOS.length())
                .mapToObj(posicao -> String.valueOf(SIMBOLOS.charAt(posicao)))
                .collect(Collectors.joining());
    }
}
