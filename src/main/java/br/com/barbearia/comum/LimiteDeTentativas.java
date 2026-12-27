package br.com.barbearia.comum;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.function.Supplier;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Freia quem tenta adivinhar códigos ou senhas. Conta por rede, no banco, para valer em todas as instâncias da API. */
@Component
public class LimiteDeTentativas {

    public static final int MAXIMO_DE_ERROS = 10;
    static final Duration JANELA = Duration.ofMinutes(15);
    private static final int BYTES_DA_REDE_IPV6 = 8;

    private final JdbcClient banco;
    private final Clock relogio;

    public LimiteDeTentativas(JdbcClient banco, Clock relogio) {
        this.banco = banco;
        this.relogio = relogio;
    }

    /** Só quem erra gasta tentativa, mas ela é contada antes da conferência. Assim, uma rajada não passa do limite. */
    public <T> T limitar(Tentativa tipo, String endereco, Supplier<T> conferencia) {
        String rede = redeDe(endereco);
        OffsetDateTime zeraEm = contar(tipo, rede);
        boolean errou = false;
        try {
            return conferencia.get();
        } catch (RuntimeException ex) {
            errou = tipo.errouCom(ex);
            throw ex;
        } finally {
            if (!errou) {
                devolver(tipo, rede, zeraEm);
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

    /** Num comando só, para duas instâncias não contarem a mesma tentativa. Devolve quando a contagem zera. */
    private OffsetDateTime contar(Tentativa tipo, String rede) {
        OffsetDateTime agora = OffsetDateTime.now(relogio);
        apagarVencidas(agora);
        return banco.sql("""
                        INSERT INTO tentativas (tipo, rede, erros, zera_em) VALUES (:tipo, :rede, 1, :zeraEm)
                        ON CONFLICT (tipo, rede) DO UPDATE SET erros = tentativas.erros + 1
                        WHERE tentativas.erros < :maximo
                        RETURNING zera_em""")
                .param("tipo", tipo.name()).param("rede", rede)
                .param("zeraEm", agora.plus(JANELA)).param("maximo", MAXIMO_DE_ERROS)
                .query(OffsetDateTime.class).optional()
                .orElseThrow(() -> new MuitasTentativasException(quantoFalta(tipo, rede, agora)));
    }

    /** Pula as que outra instância já está apagando, para uma não esperar a outra. */
    private void apagarVencidas(OffsetDateTime agora) {
        banco.sql("""
                        DELETE FROM tentativas WHERE (tipo, rede) IN (
                            SELECT tipo, rede FROM tentativas WHERE zera_em <= :agora FOR UPDATE SKIP LOCKED)""")
                .param("agora", agora).update();
    }

    private Duration quantoFalta(Tentativa tipo, String rede, OffsetDateTime agora) {
        return banco.sql("SELECT zera_em FROM tentativas WHERE tipo = :tipo AND rede = :rede")
                .param("tipo", tipo.name()).param("rede", rede)
                .query(OffsetDateTime.class).optional()
                .map(zeraEm -> Duration.between(agora, zeraEm)).orElse(Duration.ZERO);
    }

    /** Quem não tem mais nenhum erro sai do banco. Se a contagem recomeçou nesse meio tempo, não há o que devolver. */
    private void devolver(Tentativa tipo, String rede, OffsetDateTime zeraEm) {
        banco.sql("""
                        MERGE INTO tentativas USING (SELECT 1) AS uma_vez
                        ON tipo = :tipo AND rede = :rede AND zera_em = :zeraEm
                        WHEN MATCHED AND erros = 1 THEN DELETE
                        WHEN MATCHED THEN UPDATE SET erros = erros - 1""")
                .param("tipo", tipo.name()).param("rede", rede).param("zeraEm", zeraEm).update();
    }
}
