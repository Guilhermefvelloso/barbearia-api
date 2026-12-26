package br.com.barbearia.agendamento;

import java.time.LocalDateTime;
import java.util.Set;

import br.com.barbearia.cliente.ClienteRequest;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Para quem agenda pelo site: informa nome e telefone, sem saber o próprio id. */
public record AgendamentoPorTelefoneRequest(
        @Valid
        @NotNull(message = "Informe o nome e o telefone")
        ClienteRequest cliente,

        @Schema(example = "1")
        @NotNull(message = "Informe o barbeiro")
        Long barbeiroId,

        @Schema(example = "1")
        @NotNull(message = "Informe o serviço")
        Long servicoId,

        @Schema(description = "Opcional: os serviços marcados além do principal", example = "[2, 3]")
        Set<@NotNull(message = "Informe o serviço") Long> adicionalIds,

        @Schema(type = "string", example = "2027-01-15T14:00")
        @JsonFormat(pattern = "uuuu-MM-dd'T'HH:mm", lenient = OptBoolean.FALSE)
        @NotNull(message = "Informe a data e a hora")
        LocalDateTime inicio) {

    public AgendamentoPorTelefoneRequest {
        adicionalIds = adicionalIds == null ? Set.of() : adicionalIds;
    }
}
