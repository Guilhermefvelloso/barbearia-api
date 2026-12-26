package br.com.barbearia.aviso;

/**
 * Factory Method: cada subclasse decide qual canal criar em {@link #criarCanal()}.
 * Para um canal novo, basta criar outra subclasse e escolhê-la em {@link AvisoConfig}.
 */
abstract class Avisador {

    protected abstract CanalDeAviso criarCanal();

    final void avisar(Aviso aviso) throws AvisoNaoEnviadoException, InterruptedException {
        criarCanal().enviar(aviso.texto());
    }
}
