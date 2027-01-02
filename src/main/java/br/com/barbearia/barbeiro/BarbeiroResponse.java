package br.com.barbearia.barbeiro;

import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import br.com.barbearia.servico.Desenho;
import br.com.barbearia.servico.Servico;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

public record BarbeiroResponse(
        Long id,
        String nome,
        @Schema(type = "string", example = "09:00") @JsonFormat(pattern = "HH:mm") LocalTime inicioExpediente,
        @Schema(type = "string", example = "18:00") @JsonFormat(pattern = "HH:mm") LocalTime fimExpediente,
        @Schema(description = "Os dias da semana em que trabalha, de segunda a domingo") Set<DiaDaSemana> dias,
        boolean ativo,
        @Schema(description = "Os serviços ativos que o barbeiro faz") List<ServicoFeito> servicos) {

    public record ServicoFeito(
            Long id,
            String nome,
            Desenho desenho,
            @Schema(description = "Não está marcado no cadastro: vem incluído para quem faz corte e faz barba")
            boolean incluido) {
    }

    /** Os `combos` são os serviços de corte e barba ativos, que podem vir incluídos. */
    static BarbeiroResponse de(Barbeiro barbeiro, List<Servico> combos) {
        return new BarbeiroResponse(barbeiro.getId(), barbeiro.getNome(), barbeiro.getInicioExpediente(),
                barbeiro.getFimExpediente(), barbeiro.getDias(), barbeiro.isAtivo(), servicosAtivos(barbeiro, combos));
    }

    private static List<ServicoFeito> servicosAtivos(Barbeiro barbeiro, List<Servico> combos) {
        return Stream.concat(barbeiro.getServicos().stream(), combos.stream().filter(barbeiro::inclui))
                .filter(Servico::isAtivo)
                .sorted(Servico.POR_NOME)
                .map(servico -> new ServicoFeito(servico.getId(), servico.getNome(), servico.getDesenho(),
                        barbeiro.inclui(servico)))
                .toList();
    }
}
