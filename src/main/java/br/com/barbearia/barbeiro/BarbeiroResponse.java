package br.com.barbearia.barbeiro;

import java.time.LocalTime;
import java.util.List;

import br.com.barbearia.servico.Desenho;
import br.com.barbearia.servico.Servico;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

public record BarbeiroResponse(
        Long id,
        String nome,
        @Schema(type = "string", example = "09:00") @JsonFormat(pattern = "HH:mm") LocalTime inicioExpediente,
        @Schema(type = "string", example = "18:00") @JsonFormat(pattern = "HH:mm") LocalTime fimExpediente,
        boolean ativo,
        @Schema(description = "Os serviços ativos que o barbeiro faz") List<ServicoFeito> servicos) {

    public record ServicoFeito(Long id, String nome, Desenho desenho) {
    }

    static BarbeiroResponse de(Barbeiro barbeiro) {
        return new BarbeiroResponse(barbeiro.getId(), barbeiro.getNome(), barbeiro.getInicioExpediente(),
                barbeiro.getFimExpediente(), barbeiro.isAtivo(), servicosAtivos(barbeiro));
    }

    private static List<ServicoFeito> servicosAtivos(Barbeiro barbeiro) {
        return barbeiro.getServicos().stream()
                .filter(Servico::isAtivo)
                .sorted(Servico.POR_NOME)
                .map(servico -> new ServicoFeito(servico.getId(), servico.getNome(), servico.getDesenho()))
                .toList();
    }
}
