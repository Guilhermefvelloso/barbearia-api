package br.com.barbearia.agendamento;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

public record AgendamentoResponse(
        Long id,
        Long clienteId,
        String clienteNome,
        Long barbeiroId,
        String barbeiroNome,
        Long servicoId,
        String servicoNome,
        List<ServicoAdicional> adicionais,
        @Schema(type = "string", example = "2027-01-15T14:00")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm")
        LocalDateTime inicio,
        @Schema(type = "string", example = "2027-01-15T14:30")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm")
        LocalDateTime fim,
        BigDecimal preco,
        StatusAgendamento status,
        @Schema(description = "O código do cliente. Só aparece na resposta de quem agenda", example = "ABCDE-FGHJK")
        @JsonInclude(JsonInclude.Include.NON_NULL)
        String codigo) {

    static AgendamentoResponse de(Agendamento agendamento) {
        return de(agendamento, null);
    }

    static AgendamentoResponse de(Agendamento agendamento, String codigo) {
        return new AgendamentoResponse(agendamento.getId(),
                agendamento.getCliente().getId(), agendamento.getCliente().getNome(),
                agendamento.getBarbeiro().getId(), agendamento.getBarbeiro().getNome(),
                agendamento.getServico().getId(), agendamento.getServico().getNome(), ServicoAdicional.de(agendamento),
                agendamento.getInicio(), agendamento.getFim(), agendamento.getPreco(), agendamento.getStatus(), codigo);
    }
}
