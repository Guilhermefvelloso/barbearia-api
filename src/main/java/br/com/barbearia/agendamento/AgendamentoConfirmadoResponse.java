package br.com.barbearia.agendamento;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import br.com.barbearia.servico.Desenho;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

/** Sem os dados do cliente: quem digita o telefone de outra pessoa não descobre o nome dela. */
public record AgendamentoConfirmadoResponse(
        Long id,
        @Schema(description = "Com ele e o telefone, o cliente vê e cancela o horário. Não aparece de novo",
                example = "ABCDE-FGHJK")
        String codigo,
        String barbeiroNome,
        String servicoNome,
        Desenho servicoDesenho,
        List<ServicoAdicional> adicionais,
        @Schema(type = "string", example = "2027-01-15T14:00")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm")
        LocalDateTime inicio,
        @Schema(type = "string", example = "2027-01-15T14:30")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm")
        LocalDateTime fim,
        BigDecimal preco) {

    static AgendamentoConfirmadoResponse de(Agendamento agendamento, String codigo) {
        return new AgendamentoConfirmadoResponse(agendamento.getId(), codigo, agendamento.getBarbeiro().getNome(),
                agendamento.getServico().getNome(), agendamento.getServico().getDesenho(),
                ServicoAdicional.de(agendamento), agendamento.getInicio(), agendamento.getFim(),
                agendamento.getPreco());
    }
}
