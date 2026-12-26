package br.com.barbearia.aviso;

public enum TipoAviso {

    AGENDADO("Novo agendamento"),
    CANCELADO("Agendamento cancelado");

    private final String titulo;

    TipoAviso(String titulo) {
        this.titulo = titulo;
    }

    String titulo() {
        return titulo;
    }
}
