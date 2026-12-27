package br.com.barbearia.agendamento;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** O que ainda vem pela frente, para a Agenda não parecer parada quando os dias escolhidos estão vazios. */
public record ProximosResponse(
        int total,
        @Schema(description = "Vazio se não houver nenhum")
        ItemDaAgendaResponse primeiro) {

    /** Os agendamentos precisam vir em ordem de horário. */
    static ProximosResponse de(List<Agendamento> agendamentos) {
        return new ProximosResponse(agendamentos.size(),
                agendamentos.stream().findFirst().map(ItemDaAgendaResponse::de).orElse(null));
    }
}
