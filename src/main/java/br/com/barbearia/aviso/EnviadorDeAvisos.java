package br.com.barbearia.aviso;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Envia os avisos antes da resposta. Depois dela, a hospedagem pode parar a instância e o aviso se perderia.
 * Nessa hora o agendamento já está salvo, então uma falha aqui não muda nada para quem agendou.
 */
@Component
public class EnviadorDeAvisos {

    private static final Logger LOG = LoggerFactory.getLogger(EnviadorDeAvisos.class);

    private final Avisador avisador;
    // Um pedido é atendido do começo ao fim na mesma thread, então cada um só vê os seus
    private final ThreadLocal<List<Aviso>> guardados = new ThreadLocal<>();

    EnviadorDeAvisos(Avisador avisador) {
        this.avisador = avisador;
    }

    /** Só envia no fim da ação, com a conexão do banco já devolvida. São poucas, e o envio pode demorar. */
    public <T> T enviarDepoisDe(Supplier<T> acao) {
        List<Aviso> avisos = new ArrayList<>();
        guardados.set(avisos);
        try {
            return acao.get();
        } finally {
            guardados.remove();
            avisos.forEach(this::enviar);
        }
    }

    /** Se a transação for desfeita, ninguém é avisado. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void aoSalvar(Aviso aviso) {
        List<Aviso> avisos = guardados.get();
        if (avisos == null) {
            enviar(aviso);
        } else {
            avisos.add(aviso);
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
}
