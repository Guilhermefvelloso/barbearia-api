package br.com.barbearia.aviso;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Locale;
import java.util.Map;

/** Envia pelo CallMeBot: https://www.callmebot.com/blog/free-api-whatsapp-messages/ */
class CanalWhatsApp implements CanalDeAviso {

    private final ChamadaHttp http;
    private final String endereco;
    private final String telefone;
    private final String chave;

    CanalWhatsApp(ChamadaHttp http, String endereco, String telefone, String chave) {
        this.http = http;
        this.endereco = endereco;
        this.telefone = telefone;
        this.chave = chave;
    }

    @Override
    public void enviar(String texto) throws AvisoNaoEnviadoException, InterruptedException {
        String campos = ChamadaHttp.codificar(Map.of("phone", telefone, "text", texto, "apikey", chave));
        HttpResponse<String> resposta =
                http.fazer(HttpRequest.newBuilder(URI.create(endereco + "?" + campos)).GET().build());

        // O CallMeBot responde 2xx até quando recusa. O erro só aparece no texto, que pode repetir o telefone e a
        // mensagem. Ela sai da conta, porque alguém pode se chamar "Error".
        String corpo = resposta.body().toLowerCase(Locale.ROOT);
        for (String linha : texto.toLowerCase(Locale.ROOT).split("\n")) {
            corpo = corpo.replace(linha, "");
        }
        if (resposta.statusCode() / 100 != 2 || corpo.contains("error") || corpo.contains("invalid")) {
            throw new AvisoNaoEnviadoException(
                    "o CallMeBot recusou (HTTP %d). Confira o telefone e a chave".formatted(resposta.statusCode()));
        }
    }
}
