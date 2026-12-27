package br.com.barbearia.comum;

import org.springframework.security.authentication.BadCredentialsException;

/** O que tem limite de tentativas, cada um com a sua contagem, e a exceção que é um erro de quem tenta. */
public enum Tentativa {

    LOGIN(BadCredentialsException.class),
    MEU_HORARIO(RecursoNaoEncontradoException.class);

    private final Class<? extends RuntimeException> erro;

    Tentativa(Class<? extends RuntimeException> erro) {
        this.erro = erro;
    }

    boolean errouCom(RuntimeException ex) {
        return erro.isInstance(ex);
    }
}
