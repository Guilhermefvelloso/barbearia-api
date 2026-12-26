package br.com.barbearia.aviso;

class AvisadorPorWhatsApp extends Avisador {

    private final ChamadaHttp http;
    private final AvisoProperties.WhatsApp dados;

    AvisadorPorWhatsApp(ChamadaHttp http, AvisoProperties.WhatsApp dados) {
        this.http = http;
        this.dados = dados;
    }

    @Override
    protected CanalDeAviso criarCanal() {
        return new CanalWhatsApp(http, dados.endereco(), dados.telefone(), dados.chave());
    }
}
