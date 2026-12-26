package br.com.barbearia.aviso;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Tudo o que sai para o WhatsApp ou o Telegram. Os dados do cliente ficam de fora de propósito. */
public record Aviso(TipoAviso tipo, String servico, String barbeiro, LocalDateTime inicio) {

    private static final DateTimeFormatter DATA_E_HORA = DateTimeFormatter.ofPattern("dd/MM/uuuu 'às' HH:mm");

    String texto() {
        return """
                %s
                Serviço: %s
                Barbeiro: %s
                Data: %s""".formatted(tipo.titulo(), servico, barbeiro, inicio.format(DATA_E_HORA));
    }
}
