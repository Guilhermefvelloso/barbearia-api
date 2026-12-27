package br.com.barbearia.comum;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Na Vercel, quem se conecta à API é o proxy dela, que só atende por HTTPS e escreve o IP do visitante no fim do
 * X-Forwarded-For. O que vier antes, ou em outro cabeçalho desse tipo, o visitante pode ter inventado: não é lido.
 */
@Component
@Profile("producao")
@Order(Ordered.HIGHEST_PRECEDENCE)
class FiltroDaVercel extends OncePerRequestFilter {

    private static final Pattern IP = Pattern.compile("[0-9a-fA-F.:]{2,45}");

    @Override
    protected void doFilterInternal(HttpServletRequest pedido, HttpServletResponse resposta, FilterChain corrente)
            throws ServletException, IOException {
        corrente.doFilter(new PedidoPelaVercel(pedido), resposta);
    }

    private static class PedidoPelaVercel extends HttpServletRequestWrapper {

        private final String ip;

        PedidoPelaVercel(HttpServletRequest pedido) {
            super(pedido);
            this.ip = ipDoVisitante(pedido);
        }

        private static String ipDoVisitante(HttpServletRequest pedido) {
            List<String> linhas = Collections.list(pedido.getHeaders("X-Forwarded-For"));
            String ultimo = linhas.isEmpty() ? "" : linhas.getLast();
            ultimo = ultimo.substring(ultimo.lastIndexOf(',') + 1).strip();
            return IP.matcher(ultimo).matches() ? ultimo : pedido.getRemoteAddr();
        }

        @Override
        public String getRemoteAddr() {
            return ip;
        }

        @Override
        public String getRemoteHost() {
            return ip;
        }

        @Override
        public boolean isSecure() {
            return true;
        }

        @Override
        public String getScheme() {
            return "https";
        }
    }
}
