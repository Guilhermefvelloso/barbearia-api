package br.com.barbearia.aviso;

class CanalNenhum implements CanalDeAviso {

    @Override
    public void enviar(String texto) {
        // Avisos desligados
    }
}
