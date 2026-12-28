package br.com.barbearia.cliente;

/** O mesmo formato para quem se cadastra, agenda ou procura o próprio horário. */
public final class Telefone {

    public static final String FORMATO = "\\(?\\d{2}\\)? ?\\d{4,5}-?\\d{4}";
    public static final String DICA = "Use DDD + número, como (21) 99999-1234";

    private Telefone() {
    }

    /** Guarda só os números, para (21) 99999-1234 e 21999991234 serem o mesmo telefone. */
    public static String soDigitos(String telefone) {
        return telefone.replaceAll("\\D", "");
    }

    /** De 21999991234 para (21) 99999-1234. */
    public static String formatar(String digitos) {
        return digitos.replaceFirst("^(\\d{2})(\\d{4,5})(\\d{4})$", "($1) $2-$3");
    }

    /** O celular tem um 9 depois do DDD e um número a mais que o fixo. */
    public static boolean ehCelular(String digitos) {
        return digitos.matches("[1-9]{2}9\\d{8}");
    }
}
