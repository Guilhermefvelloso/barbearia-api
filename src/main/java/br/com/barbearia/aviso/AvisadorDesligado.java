package br.com.barbearia.aviso;

class AvisadorDesligado extends Avisador {

    @Override
    protected CanalDeAviso criarCanal() {
        return new CanalNenhum();
    }
}
