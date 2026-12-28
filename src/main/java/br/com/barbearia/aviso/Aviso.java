package br.com.barbearia.aviso;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import br.com.barbearia.cliente.Telefone;

/**
 * Tudo o que sai para o WhatsApp ou o Telegram. Leva o nome e o telefone, para a barbearia falar com o cliente.
 * O código fica de fora de propósito: com ele e o telefone, dá para cancelar o horário.
 */
public record Aviso(TipoAviso tipo, String cliente, String telefone, String servico, List<String> adicionais,
        String barbeiro, LocalDateTime inicio) {

    private static final DateTimeFormatter DATA_E_HORA = DateTimeFormatter.ofPattern("dd/MM/uuuu 'às' HH:mm");

    String texto() {
        List<String> linhas = new ArrayList<>();
        linhas.add(tipo.titulo());
        linhas.add("Cliente: " + NomeNoAviso.limpar(cliente));
        linhas.add("Telefone: " + Telefone.formatar(telefone));
        linhas.add("Serviço: " + servico);
        if (!adicionais.isEmpty()) {
            linhas.add("Adicionais: " + String.join(", ", adicionais));
        }
        linhas.add("Barbeiro: " + barbeiro);
        linhas.add("Data: " + inicio.format(DATA_E_HORA));
        if (Telefone.ehCelular(telefone)) {
            linhas.add("Conversar: https://wa.me/55" + telefone);
        }
        return String.join("\n", linhas);
    }

    /** Sem os dados do cliente, para eles não irem aos logs. */
    @Override
    public String toString() {
        return "Aviso[%s, protegido]".formatted(tipo);
    }
}
