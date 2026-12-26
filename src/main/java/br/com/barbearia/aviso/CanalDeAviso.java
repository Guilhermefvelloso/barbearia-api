package br.com.barbearia.aviso;

/** Por onde o aviso sai. */
interface CanalDeAviso {

    void enviar(String texto) throws AvisoNaoEnviadoException, InterruptedException;
}
