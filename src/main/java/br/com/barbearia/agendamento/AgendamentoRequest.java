package br.com.barbearia.agendamento;

import java.time.LocalDateTime;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record AgendamentoRequest(
        @Schema(example = "1")
        @NotNull(message = "Informe o cliente")
        Long clienteId,

        @Schema(example = "1")
        @NotNull(message = "Informe o barbeiro")
        Long barbeiroId,

        @Schema(example = "1")
        @NotNull(message = "Informe o serviço")
        Long servicoId,

        @Schema(description = "Opcional: os serviços marcados além do principal", example = "[2, 3]")
        Set<@NotNull(message = "Informe o serviço") Long> adicionalIds,

        // Sem tolerância, para 30 de fevereiro ser recusado em vez de virar dia 28
        @Schema(type = "string", example = "2027-01-15T14:00")
        @JsonFormat(pattern = "uuuu-MM-dd'T'HH:mm", lenient = OptBoolean.FALSE)
        @NotNull(message = "Informe a data e a hora")
        LocalDateTime inicio) {

    public AgendamentoRequest {
        adicionalIds = adicionalIds == null ? Set.of() : adicionalIds;
    }
}
