package br.com.barbearia.comum;

import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;

/** Quem digitou o endereço ou clicou num link espera uma página. O JavaScript do site e outros programas, um JSON. */
public final class Navegacao {

    private static final Set<String> METODOS = Set.of("GET", "HEAD");
    private static final MediaTypeRequestMatcher HTML = paginaHtml();

    private Navegacao() {
    }

    public static boolean esperaUmaPagina(HttpServletRequest pedido) {
        return METODOS.contains(pedido.getMethod()) && HTML.matches(pedido);
    }

    private static MediaTypeRequestMatcher paginaHtml() {
        MediaTypeRequestMatcher html = new MediaTypeRequestMatcher(MediaType.TEXT_HTML);
        html.setIgnoredMediaTypes(Set.of(MediaType.ALL));
        return html;
    }
}
