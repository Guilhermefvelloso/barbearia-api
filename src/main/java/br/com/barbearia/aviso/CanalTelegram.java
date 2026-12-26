package br.com.barbearia.aviso;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.Map;

/** Envia por um bot do Telegram: https://core.telegram.org/bots/api#sendmessage */
class CanalTelegram implements CanalDeAviso {

    private final ChamadaHttp http;
    private final String endereco;
    private final String token;
    private final String chatId;

    CanalTelegram(ChamadaHttp http, String endereco, String token, String chatId) {
        this.http = http;
        this.endereco = endereco;
        this.token = token;
        this.chatId = chatId;
    }

    @Override
    public void enviar(String texto) throws AvisoNaoEnviadoException, InterruptedException {
        HttpResponse<String> resposta = http.fazer(HttpRequest
                .newBuilder(URI.create("%s/bot%s/sendMessage".formatted(endereco, token)))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(BodyPublishers.ofString(ChamadaHttp.codificar(Map.of("chat_id", chatId, "text", texto))))
                .build());

        if (resposta.statusCode() != 200) {
            throw new AvisoNaoEnviadoException(
                    "o Telegram recusou (HTTP %d). Confira o token e o chat".formatted(resposta.statusCode()));
        }
    }
}
