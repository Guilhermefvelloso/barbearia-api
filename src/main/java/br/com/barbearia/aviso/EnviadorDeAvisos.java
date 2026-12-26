package br.com.barbearia.aviso;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Só age depois que o agendamento está salvo, e em outra thread, para a resposta ao cliente não esperar o aviso. */
@Component
class EnviadorDeAvisos {

    private static final Logger LOG = LoggerFactory.getLogger(EnviadorDeAvisos.class);
    private static final int MAXIMO_NA_FILA = 100;

    private final Avisador avisador;
    // Um por vez, na ordem em que aconteceram
    private final ExecutorService fila = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(MAXIMO_NA_FILA), Thread.ofPlatform().name("avisos").daemon().factory());

    EnviadorDeAvisos(Avisador avisador) {
        this.avisador = avisador;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void aoSalvar(Aviso aviso) {
        try {
            fila.execute(() -> enviar(aviso));
        } catch (RejectedExecutionException ex) {
            LOG.warn("Aviso descartado: há avisos demais esperando. O agendamento continua valendo.");
        }
    }

    private void enviar(Aviso aviso) {
        try {
            avisador.avisar(aviso);
        } catch (AvisoNaoEnviadoException ex) {
            LOG.warn("Aviso não enviado: {}. O agendamento continua valendo.", ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException ex) {
            // Só o tipo do erro: a mensagem poderia trazer o endereço da chamada, com a chave
            LOG.warn("Aviso não enviado ({}). O agendamento continua valendo.", ex.getClass().getSimpleName());
        }
    }

    /** Ao desligar a API, dá um tempo curto para o que já estava na fila. */
    @PreDestroy
    void encerrar() throws InterruptedException {
        fila.shutdown();
        if (!fila.awaitTermination(5, TimeUnit.SECONDS)) {
            fila.shutdownNow();
        }
    }
}
