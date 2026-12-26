package br.com.barbearia.aviso;

class AvisadorPorTelegram extends Avisador {

    private final ChamadaHttp http;
    private final AvisoProperties.Telegram dados;

    AvisadorPorTelegram(ChamadaHttp http, AvisoProperties.Telegram dados) {
        this.http = http;
        this.dados = dados;
    }

    @Override
    protected CanalDeAviso criarCanal() {
        return new CanalTelegram(http, dados.endereco(), dados.token(), dados.chatId());
    }
}
