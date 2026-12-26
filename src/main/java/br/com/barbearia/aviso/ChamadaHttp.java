package br.com.barbearia.aviso;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/** Faz a chamada com tempo limite. Os erros saem sem o endereço, porque ele leva a chave ou o token. */
class ChamadaHttp {

    private final HttpClient cliente;
    private final Duration limite;

    ChamadaHttp(Duration limite) {
        this.cliente = HttpClient.newBuilder().connectTimeout(limite).build();
        this.limite = limite;
    }

    HttpResponse<String> fazer(HttpRequest pedido) throws AvisoNaoEnviadoException, InterruptedException {
        // O limite vale para a chamada inteira, até o fim da resposta
        CompletableFuture<HttpResponse<String>> chamada = cliente.sendAsync(pedido, BodyHandlers.ofString());
        try {
            return chamada.get(limite.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            throw new AvisoNaoEnviadoException("não respondeu em %d ms".formatted(limite.toMillis()));
        } catch (ExecutionException ex) {
            throw new AvisoNaoEnviadoException("falha na conexão (%s)".formatted(ex.getCause().getClass().getSimpleName()));
        } finally {
            chamada.cancel(true);
        }
    }

    static String codificar(Map<String, String> campos) {
        return campos.entrySet().stream()
                .map(campo -> campo.getKey() + "=" + URLEncoder.encode(campo.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }
}
