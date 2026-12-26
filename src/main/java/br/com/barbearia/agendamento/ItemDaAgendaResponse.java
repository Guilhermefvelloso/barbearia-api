package br.com.barbearia.agendamento;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import br.com.barbearia.servico.Desenho;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

/** Uma linha da Agenda, com o que a barbearia precisa para atender e ligar para o cliente. */
public record ItemDaAgendaResponse(
        Long id,
        String clienteNome,
        @Schema(example = "21999991234")
        String clienteTelefone,
        String servicoNome,
        Desenho servicoDesenho,
        List<ServicoAdicional> adicionais,
        Long barbeiroId,
        String barbeiroNome,
        @Schema(type = "string", example = "2027-01-15T14:00")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm")
        LocalDateTime inicio,
        @Schema(type = "string", example = "2027-01-15T14:30")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm")
        LocalDateTime fim,
        BigDecimal preco,
        StatusAgendamento status) {

    static ItemDaAgendaResponse de(Agendamento agendamento) {
        return new ItemDaAgendaResponse(agendamento.getId(),
                agendamento.getCliente().getNome(), agendamento.getCliente().getTelefone(),
                agendamento.getServico().getNome(), agendamento.getServico().getDesenho(),
                ServicoAdicional.de(agendamento),
                agendamento.getBarbeiro().getId(), agendamento.getBarbeiro().getNome(),
                agendamento.getInicio(), agendamento.getFim(), agendamento.getPreco(), agendamento.getStatus());
    }
}
