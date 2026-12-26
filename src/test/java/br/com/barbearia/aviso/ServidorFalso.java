package br.com.barbearia.aviso;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** Faz o papel do CallMeBot e do Telegram neste computador. Nenhum teste chama os de verdade. */
class ServidorFalso implements AutoCloseable {

    record Pedido(String metodo, String caminho, Map<String, String> campos) {
    }

    final BlockingQueue<Pedido> pedidos = new LinkedBlockingQueue<>();
    private final HttpServer servidor;
    private volatile int status;
    private volatile String resposta;
    private volatile Runnable antesDeResponder;

    ServidorFalso() {
        try {
            servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        servidor.setExecutor(Executors.newCachedThreadPool(Thread.ofPlatform().daemon().factory()));
        servidor.createContext("/", this::atender);
        servidor.start();
        responder(200, "ok");
    }

    String endereco() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    void responder(int status, String resposta) {
        this.status = status;
        this.resposta = resposta;
        this.antesDeResponder = () -> { };
        pedidos.clear();
    }

    void antesDeResponder(Runnable acao) {
        this.antesDeResponder = acao;
    }

    private void atender(HttpExchange troca) throws IOException {
        try (troca) {
            String corpo = new String(troca.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String campos = corpo.isEmpty() ? troca.getRequestURI().getRawQuery() : corpo;
            antesDeResponder.run();
            pedidos.add(new Pedido(troca.getRequestMethod(), troca.getRequestURI().getPath(), ler(campos)));
            byte[] bytes = resposta.getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(status, bytes.length);
            troca.getResponseBody().write(bytes);
        }
    }

    private static Map<String, String> ler(String campos) {
        Map<String, String> lidos = new TreeMap<>();
        for (String campo : campos.split("&")) {
            String[] partes = campo.split("=", 2);
            lidos.put(partes[0], URLDecoder.decode(partes[1], StandardCharsets.UTF_8));
        }
        return lidos;
    }

    @Override
    public void close() {
        servidor.stop(0);
    }
}
