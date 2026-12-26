package br.com.barbearia.agendamento;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import br.com.barbearia.servico.Desenho;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

/** O que o cliente vê do próprio horário. Não repete o nome nem o telefone. */
public record MeuHorarioResponse(
        String servicoNome,
        Desenho servicoDesenho,
        List<ServicoAdicional> adicionais,
        String barbeiroNome,
        @Schema(type = "string", example = "2027-01-15T14:00")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm")
        LocalDateTime inicio,
        @Schema(type = "string", example = "2027-01-15T14:30")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm")
        LocalDateTime fim,
        BigDecimal preco,
        StatusAgendamento status,
        @Schema(description = "Falso se já foi cancelado ou se o horário já passou")
        boolean podeCancelar) {

    static MeuHorarioResponse de(Agendamento agendamento, LocalDateTime agora) {
        return new MeuHorarioResponse(agendamento.getServico().getNome(), agendamento.getServico().getDesenho(),
                ServicoAdicional.de(agendamento), agendamento.getBarbeiro().getNome(),
                agendamento.getInicio(), agendamento.getFim(), agendamento.getPreco(), agendamento.getStatus(),
                agendamento.getStatus() == StatusAgendamento.AGENDADO && !agendamento.comecouAntesDe(agora));
    }
}
