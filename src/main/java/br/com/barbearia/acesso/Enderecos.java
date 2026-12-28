package br.com.barbearia.acesso;

import br.com.barbearia.comum.Navegacao;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;
import org.springframework.web.servlet.resource.ResourceUrlProvider;
import org.springframework.web.util.UrlPathHelper;

/**
 * Separa o endereço restrito, que pede login, do que não existe, que mostra a página 404. Só é consultado depois que o
 * pedido já foi recusado: um engano aqui troca uma resposta pela outra, mas não abre nada.
 */
@Component
class Enderecos {

    private final ObjectProvider<HandlerMapping> mapas;
    private final ResourceUrlProvider arquivos;

    Enderecos(ObjectProvider<HandlerMapping> mapas, ResourceUrlProvider arquivos) {
        this.mapas = mapas;
        this.arquivos = arquivos;
    }

    boolean existe(HttpServletRequest pedido) {
        try {
            return alguemResponde(pedido);
        } finally {
            // O mapa anota aqui o formato da resposta certa, que não serve para a de erro. O Spring também apaga.
            pedido.removeAttribute(HandlerMapping.PRODUCIBLE_MEDIA_TYPES_ATTRIBUTE);
        }
    }

    /** Pergunta aos mesmos mapas que o Spring usa para achar quem responde. Uma rota nova já aparece neles. */
    private boolean alguemResponde(HttpServletRequest pedido) {
        for (HandlerMapping mapa : mapas.orderedStream().toList()) {
            try {
                HandlerExecutionChain achado = mapa.getHandler(pedido);
                if (achado != null) {
                    // O mapa dos arquivos aceita qualquer endereço, mesmo quando não há arquivo nenhum nele
                    return !(achado.getHandler() instanceof ResourceHttpRequestHandler) || temArquivo(pedido);
                }
            } catch (HttpRequestMethodNotSupportedException ex) {
                // Só recebe dados, como o /meu-horario. Para quem digitou o endereço, não há página aqui
                return !Navegacao.esperaUmaPagina(pedido);
            } catch (Exception ex) {
                return true; // O endereço existe, mas pede outros parâmetros ou outro formato
            }
        }
        return false;
    }

    private boolean temArquivo(HttpServletRequest pedido) {
        return arquivos.getForLookupPath(UrlPathHelper.defaultInstance.getPathWithinApplication(pedido)) != null;
    }
}
