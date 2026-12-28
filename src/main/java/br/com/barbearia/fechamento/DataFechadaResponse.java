package br.com.barbearia.fechamento;

import java.time.LocalDate;

import br.com.barbearia.barbeiro.Barbeiro;
import io.swagger.v3.oas.annotations.media.Schema;

public record DataFechadaResponse(
        Long id,
        LocalDate data,
        @Schema(description = "Vazio quando a data vale para a barbearia toda") Long barbeiroId,
        String barbeiroNome,
        String motivo) {

    static DataFechadaResponse de(DataFechada fechada) {
        Barbeiro barbeiro = fechada.getBarbeiro();
        return new DataFechadaResponse(fechada.getId(), fechada.getData(),
                barbeiro == null ? null : barbeiro.getId(), barbeiro == null ? null : barbeiro.getNome(),
                fechada.getMotivo());
    }
}
