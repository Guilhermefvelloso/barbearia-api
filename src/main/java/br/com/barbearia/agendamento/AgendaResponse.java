package br.com.barbearia.agendamento;

import java.math.BigDecimal;
import java.util.List;

/** Os agendamentos ativos de um período, em ordem de horário. */
public record AgendaResponse(int total, BigDecimal valorPrevisto, List<ItemDaAgendaResponse> agendamentos) {

    static AgendaResponse de(List<Agendamento> agendamentos) {
        BigDecimal valorPrevisto = agendamentos.stream().map(Agendamento::getPreco)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new AgendaResponse(agendamentos.size(), valorPrevisto,
                agendamentos.stream().map(ItemDaAgendaResponse::de).toList());
    }
}
