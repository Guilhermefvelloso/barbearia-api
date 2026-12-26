package br.com.barbearia.agendamento;

import java.util.List;

import br.com.barbearia.servico.Desenho;

/** Um serviço marcado além do principal. */
public record ServicoAdicional(Long id, String nome, Desenho desenho) {

    static List<ServicoAdicional> de(Agendamento agendamento) {
        return agendamento.getAdicionais().stream()
                .map(servico -> new ServicoAdicional(servico.getId(), servico.getNome(), servico.getDesenho()))
                .toList();
    }
}
