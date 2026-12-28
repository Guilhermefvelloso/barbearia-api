package br.com.barbearia.barbeiro;

import java.time.LocalTime;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record BarbeiroRequest(
        @Schema(example = "Carlos Souza")
        @NotBlank(message = "Informe o nome")
        @Size(max = 100, message = "Use no máximo 100 caracteres")
        String nome,

        @Schema(type = "string", example = "09:00")
        @JsonFormat(pattern = "HH:mm")
        @NotNull(message = "Informe o início do expediente")
        LocalTime inicioExpediente,

        @Schema(type = "string", example = "18:00")
        @JsonFormat(pattern = "HH:mm")
        @NotNull(message = "Informe o fim do expediente")
        LocalTime fimExpediente,

        @Schema(description = "Os dias da semana em que o barbeiro trabalha",
                example = "[\"SEGUNDA\", \"TERCA\", \"QUARTA\", \"QUINTA\", \"SEXTA\", \"SABADO\"]")
        @NotEmpty(message = "Escolha pelo menos um dia")
        Set<@NotNull(message = "Informe o dia") DiaDaSemana> dias,

        @Schema(description = "Os serviços que o barbeiro faz", example = "[1, 2]")
        @NotEmpty(message = "Escolha pelo menos um serviço")
        Set<@NotNull(message = "Informe o serviço") Long> servicoIds) {
}
