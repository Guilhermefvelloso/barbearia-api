package br.com.barbearia.aviso;

/** A mensagem vai para os logs, então nunca pode ter telefone, chave, token ou endereço da chamada. */
class AvisoNaoEnviadoException extends Exception {

    AvisoNaoEnviadoException(String motivo) {
        super(motivo);
    }
}
