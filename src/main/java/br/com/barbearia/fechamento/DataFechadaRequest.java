package br.com.barbearia.fechamento;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DataFechadaRequest(
        @Schema(example = "2027-12-25")
        @NotNull(message = "Informe a data")
        LocalDate data,

        @Schema(description = "Opcional: sem ele, a data fecha para a barbearia toda", example = "1")
        Long barbeiroId,

        @Schema(description = "Opcional: só a barbearia vê", example = "Natal")
        @Size(max = 100, message = "Use no máximo 100 caracteres")
        String motivo) {

    public DataFechadaRequest {
        motivo = motivo == null || motivo.isBlank() ? null : motivo.strip();
    }
}
