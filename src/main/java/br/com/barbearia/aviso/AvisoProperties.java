package br.com.barbearia.aviso;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Vem de variáveis de ambiente (veja o application.yml). O toString não mostra os valores, para eles não irem aos logs. */
@ConfigurationProperties("barbearia.avisos")
record AvisoProperties(
        @DefaultValue("nenhum") String canal,
        @DefaultValue("3s") Duration tempoLimite,
        @DefaultValue WhatsApp whatsapp,
        @DefaultValue Telegram telegram) {

    record WhatsApp(
            @DefaultValue("https://api.callmebot.com/whatsapp.php") String endereco,
            @DefaultValue("") String telefone,
            @DefaultValue("") String chave) {

        /** Aceita +55 (21) 99999-1234 e guarda +5521999991234. */
        WhatsApp {
            telefone = telefone.replaceAll("[\\s()-]", "");
            chave = chave.strip();
        }

        @Override
        public String toString() {
            return "WhatsApp[protegido]";
        }
    }

    record Telegram(
            @DefaultValue("https://api.telegram.org") String endereco,
            @DefaultValue("") String token,
            @DefaultValue("") String chatId) {

        Telegram {
            token = token.strip();
            chatId = chatId.strip();
        }

        @Override
        public String toString() {
            return "Telegram[protegido]";
        }
    }

    @Override
    public String toString() {
        return "AvisoProperties[protegido]";
    }
}
