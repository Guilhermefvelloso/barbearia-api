package br.com.barbearia.agendamento;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

/** O início já vem no formato que o POST /agendamentos recebe. */
public record HorarioLivreResponse(
        @Schema(type = "string", example = "2027-01-15T14:00")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm")
        LocalDateTime inicio,
        @Schema(type = "string", example = "2027-01-15T14:30")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm")
        LocalDateTime fim) {
}
