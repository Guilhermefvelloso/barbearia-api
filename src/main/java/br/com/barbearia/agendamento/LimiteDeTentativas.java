package br.com.barbearia.agendamento;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import br.com.barbearia.comum.MuitasTentativasException;
import br.com.barbearia.comum.RecursoNaoEncontradoException;
import org.springframework.stereotype.Component;

/** Freia quem tenta adivinhar códigos. Conta por endereço de rede, na memória: reiniciar a API zera a contagem. */
@Component
class LimiteDeTentativas {

    static final int MAXIMO_DE_ERROS = 10;
    static final Duration JANELA = Duration.ofMinutes(15);
    static final int MAXIMO_DE_ENDERECOS = 10_000;

    private record Contagem(int erros, Instant zeraEm) {
    }

    private final Clock relogio;
    private final Map<String, Contagem> porEndereco = new LinkedHashMap<>() {
        /** Acima do máximo, sai o mais antigo, para a memória não crescer sem fim. */
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Contagem> maisAntigo) {
            return size() > MAXIMO_DE_ENDERECOS;
        }
    };

    LimiteDeTentativas(Clock relogio) {
        this.relogio = relogio;
    }

    /** Só quem erra gasta tentativa, mas ela é contada antes da busca. Assim, uma rajada não passa do limite. */
    <T> T limitar(String endereco, Supplier<T> busca) {
        contar(endereco);
        boolean errou = false;
        try {
            return busca.get();
        } catch (RecursoNaoEncontradoException ex) {
            errou = true;
            throw ex;
        } finally {
            if (!errou) {
                devolver(endereco);
            }
        }
    }

    private synchronized void contar(String endereco) {
        Instant agora = relogio.instant();
        Contagem atual = porEndereco.get(endereco);
        if (atual == null || !agora.isBefore(atual.zeraEm())) {
            porEndereco.remove(endereco);
            atual = new Contagem(0, agora.plus(JANELA));
        }
        if (atual.erros() == MAXIMO_DE_ERROS) {
            throw new MuitasTentativasException(Duration.between(agora, atual.zeraEm()));
        }
        porEndereco.put(endereco, new Contagem(atual.erros() + 1, atual.zeraEm()));
    }

    private synchronized void devolver(String endereco) {
        porEndereco.computeIfPresent(endereco, (chave, atual) ->
                atual.erros() == 1 ? null : new Contagem(atual.erros() - 1, atual.zeraEm()));
    }
}
