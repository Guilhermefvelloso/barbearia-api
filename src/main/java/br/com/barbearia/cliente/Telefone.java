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
}
