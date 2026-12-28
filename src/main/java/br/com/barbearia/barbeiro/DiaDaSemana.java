package br.com.barbearia.barbeiro;

import java.time.LocalDate;

/** Na ordem do {@link java.time.DayOfWeek}, que também começa na segunda. */
public enum DiaDaSemana {
    SEGUNDA,
    TERCA,
    QUARTA,
    QUINTA,
    SEXTA,
    SABADO,
    DOMINGO;

    public static DiaDaSemana de(LocalDate data) {
        return values()[data.getDayOfWeek().ordinal()];
    }
}
