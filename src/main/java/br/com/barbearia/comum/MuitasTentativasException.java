package br.com.barbearia.comum;

import java.time.Duration;

/** Erros demais em pouco tempo (HTTP 429). */
public class MuitasTentativasException extends RuntimeException {

    private final Duration espera;

    public MuitasTentativasException(Duration espera) {
        super("Muitas tentativas. Espere %s e tente de novo.".formatted(emMinutos(espera)));
        this.espera = espera;
    }

    public Duration getEspera() {
        return espera;
    }

    private static String emMinutos(Duration espera) {
        long minutos = espera.plusSeconds(59).toMinutes();
        return minutos <= 1 ? "1 minuto" : minutos + " minutos";
    }
}
