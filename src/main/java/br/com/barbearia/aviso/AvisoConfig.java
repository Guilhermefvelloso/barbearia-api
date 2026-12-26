package br.com.barbearia.aviso;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Escolhe o avisador. Se faltar algo na configuração, os avisos ficam desligados e o resto funciona normalmente. */
@Configuration
@EnableConfigurationProperties(AvisoProperties.class)
class AvisoConfig {

    private static final Logger LOG = LoggerFactory.getLogger(AvisoConfig.class);

    @Bean
    Avisador avisador(AvisoProperties dados) {
        ChamadaHttp http = new ChamadaHttp(dados.tempoLimite());
        return switch (dados.canal().strip().toLowerCase(Locale.ROOT)) {
            case "", "nenhum" -> new AvisadorDesligado();
            case "whatsapp" -> porWhatsApp(http, dados.whatsapp());
            case "telegram" -> porTelegram(http, dados.telegram());
            default -> desligado("AVISO_CANAL precisa ser whatsapp, telegram ou nenhum");
        };
    }

    private Avisador porWhatsApp(ChamadaHttp http, AvisoProperties.WhatsApp dados) {
        if (!dados.telefone().matches("\\+\\d{10,15}")) {
            return desligado("AVISO_WHATSAPP_TELEFONE precisa ter +, código do país, DDD e número");
        }
        if (dados.chave().isEmpty()) {
            return desligado("falta AVISO_WHATSAPP_CHAVE");
        }
        LOG.info("Avisos ligados pelo WhatsApp.");
        return new AvisadorPorWhatsApp(http, dados);
    }

    private Avisador porTelegram(ChamadaHttp http, AvisoProperties.Telegram dados) {
        if (!dados.token().matches("\\d+:[\\w-]+")) {
            return desligado("AVISO_TELEGRAM_TOKEN precisa ser o token que o BotFather mostrou");
        }
        if (dados.chatId().isEmpty()) {
            return desligado("falta AVISO_TELEGRAM_CHAT");
        }
        LOG.info("Avisos ligados pelo Telegram.");
        return new AvisadorPorTelegram(http, dados);
    }

    /** Diz só o nome da variável. O valor pode ser uma chave colada no lugar errado. */
    private Avisador desligado(String motivo) {
        LOG.warn("Avisos desligados: {}.", motivo);
        return new AvisadorDesligado();
    }
}
