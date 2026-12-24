package br.com.barbearia.comum;

/** O pedido quebra uma regra da barbearia (HTTP 422). */
public class RegraNegocioException extends RuntimeException {

    public RegraNegocioException(String mensagem) {
        super(mensagem);
    }
}
