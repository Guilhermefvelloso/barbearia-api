package br.com.barbearia.acesso;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Guarda os cookies e devolve o token no cabeçalho, como o site faz. */
class Navegador {

    final Map<String, String> cookies = new HashMap<>();
    /** Os cabeçalhos que um proxy no caminho acrescentaria. */
    final Map<String, String> doProxy = new LinkedHashMap<>();
    int porta;

    private final HttpClient http = HttpClient.newHttpClient();
    private List<String> recebidos = List.of();

    Navegador(int porta, String endereco) {
        this.porta = porta;
        doProxy.put("X-Forwarded-For", endereco);
    }

    HttpResponse<String> entrar(String usuario, String senha) throws Exception {
        if (!cookies.containsKey("XSRF-TOKEN")) {
            pedir("GET", "/entrar.html", null);
        }
        return enviar("POST", "/entrar", "application/x-www-form-urlencoded",
                "usuario=" + URLEncoder.encode(usuario, UTF_8) + "&senha=" + URLEncoder.encode(senha, UTF_8));
    }

    HttpResponse<String> pedir(String metodo, String caminho, String json) throws Exception {
        return enviar(metodo, caminho, "application/json", json);
    }

    /** Se a Agenda abre para quem está com estes cookies. */
    boolean estaDentro() throws Exception {
        return pedir("GET", "/agendamentos/recentes", null).statusCode() == 200;
    }

    private HttpResponse<String> enviar(String metodo, String caminho, String tipo, String corpo) throws Exception {
        HttpRequest.Builder pedido = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho))
                .method(metodo, corpo == null ? BodyPublishers.noBody() : BodyPublishers.ofString(corpo))
                .header("Content-Type", tipo)
                .header("X-XSRF-TOKEN", cookies.getOrDefault("XSRF-TOKEN", "nenhum"));
        doProxy.forEach(pedido::header);
        if (!cookies.isEmpty()) {
            pedido.header("Cookie", cookies.entrySet().stream()
                    .map(cookie -> cookie.getKey() + "=" + cookie.getValue()).collect(Collectors.joining("; ")));
        }
        HttpResponse<String> resposta = http.send(pedido.build(), BodyHandlers.ofString());
        recebidos = resposta.headers().allValues("Set-Cookie");
        recebidos.forEach(this::guardar);
        return resposta;
    }

    private void guardar(String recebido) {
        String[] nomeEValor = recebido.split(";")[0].split("=", 2);
        if (nomeEValor[1].isEmpty()) {
            cookies.remove(nomeEValor[0]);
        } else {
            cookies.put(nomeEValor[0], nomeEValor[1]);
        }
    }

    /** O cookie com esse nome na última resposta, com os atributos. */
    String recebido(String nome) {
        return recebidos.stream().filter(cookie -> cookie.startsWith(nome + "=")).toList().getLast();
    }
}
