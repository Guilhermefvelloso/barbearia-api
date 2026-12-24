package br.com.barbearia.agendamento;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

public record AgendamentoResponse(
        Long id,
        Long clienteId,
        String clienteNome,
        Long barbeiroId,
        String barbeiroNome,
        Long servicoId,
        String servicoNome,
        @Schema(type = "string", example = "2027-01-15T14:00")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm")
        LocalDateTime inicio,
        @Schema(type = "string", example = "2027-01-15T14:30")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm")
        LocalDateTime fim,
        BigDecimal preco,
        StatusAgendamento status) {

    static AgendamentoResponse de(Agendamento agendamento) {
        return new AgendamentoResponse(agendamento.getId(),
                agendamento.getCliente().getId(), agendamento.getCliente().getNome(),
                agendamento.getBarbeiro().getId(), agendamento.getBarbeiro().getNome(),
                agendamento.getServico().getId(), agendamento.getServico().getNome(),
                agendamento.getInicio(), agendamento.getFim(), agendamento.getPreco(), agendamento.getStatus());
    }
}
