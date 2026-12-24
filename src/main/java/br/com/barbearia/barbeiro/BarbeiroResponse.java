package br.com.barbearia.barbeiro;

import java.time.LocalTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

public record BarbeiroResponse(
        Long id,
        String nome,
        @Schema(type = "string", example = "09:00") @JsonFormat(pattern = "HH:mm") LocalTime inicioExpediente,
        @Schema(type = "string", example = "18:00") @JsonFormat(pattern = "HH:mm") LocalTime fimExpediente,
        boolean ativo) {

    static BarbeiroResponse de(Barbeiro barbeiro) {
        return new BarbeiroResponse(barbeiro.getId(), barbeiro.getNome(), barbeiro.getInicioExpediente(),
                barbeiro.getFimExpediente(), barbeiro.isAtivo());
    }
}
