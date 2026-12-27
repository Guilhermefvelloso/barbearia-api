package br.com.barbearia.comum;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Freia quem tenta adivinhar códigos ou senhas. Conta por rede, na memória: reiniciar a API zera a contagem. */
public class LimiteDeTentativas {

    public static final int MAXIMO_DE_ERROS = 10;
    static final Duration JANELA = Duration.ofMinutes(15);
    static final int MAXIMO_DE_REDES = 10_000;
    private static final int BYTES_DA_REDE_IPV6 = 8;

    private record Contagem(int erros, Instant zeraEm) {
    }

    private final Clock relogio;
    private final Class<? extends RuntimeException> erro;
    private final Map<String, Contagem> porRede = new LinkedHashMap<>() {
        /** Acima do máximo, sai a mais antiga, para a memória não crescer sem fim. */
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Contagem> maisAntiga) {
            return size() > MAXIMO_DE_REDES;
        }
    };

    /** O tipo diz qual exceção é um erro de quem tenta. As outras não contam. */
    public LimiteDeTentativas(Clock relogio, Class<? extends RuntimeException> erro) {
        this.relogio = relogio;
        this.erro = erro;
    }

    /** Só quem erra gasta tentativa, mas ela é contada antes da conferência. Assim, uma rajada não passa do limite. */
    public <T> T limitar(String endereco, Supplier<T> conferencia) {
        String rede = redeDe(endereco);
        contar(rede);
        boolean errou = false;
        try {
            return conferencia.get();
        } catch (RuntimeException ex) {
            errou = erro.isInstance(ex);
            throw ex;
        } finally {
            if (!errou) {
                devolver(rede);
            }
        }
    }

    /** No IPv6, cada conexão recebe uma rede inteira (/64) e poderia trocar de endereço a cada erro. */
    private static String redeDe(String endereco) {
        if (!endereco.contains(":")) {
            return endereco;
        }
        try {
            byte[] bytes = InetAddress.getByName(endereco).getAddress();
            return bytes.length > BYTES_DA_REDE_IPV6 ? HexFormat.of().formatHex(bytes, 0, BYTES_DA_REDE_IPV6) : endereco;
        } catch (UnknownHostException ex) {
            return endereco;
        }
    }

    private synchronized void contar(String rede) {
        Instant agora = relogio.instant();
        Contagem atual = porRede.get(rede);
        if (atual == null || !agora.isBefore(atual.zeraEm())) {
            porRede.remove(rede);
            atual = new Contagem(0, agora.plus(JANELA));
        }
        if (atual.erros() == MAXIMO_DE_ERROS) {
            throw new MuitasTentativasException(Duration.between(agora, atual.zeraEm()));
        }
        porRede.put(rede, new Contagem(atual.erros() + 1, atual.zeraEm()));
    }

    private synchronized void devolver(String rede) {
        porRede.computeIfPresent(rede, (chave, atual) ->
                atual.erros() == 1 ? null : new Contagem(atual.erros() - 1, atual.zeraEm()));
    }
}
