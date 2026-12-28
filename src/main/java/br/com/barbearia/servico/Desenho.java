package br.com.barbearia.servico;

/** O tipo do serviço. Escolhe a foto e o desenho do site, e diz o que não pode ser marcado junto. */
public enum Desenho {
    CORTE,
    BARBA,
    CORTE_E_BARBA,
    SOBRANCELHA,
    NEVOU,
    LUZES,
    GENERICO;

    /** Corte e barba já traz os dois. Marcar um deles junto seria cobrar duas vezes. */
    public boolean jaInclui(Desenho outro) {
        return this == CORTE_E_BARBA && (outro == CORTE || outro == BARBA);
    }

    /** Os que mudam o cabelo. Cada agendamento leva só um. */
    public boolean ehDeCabelo() {
        return this == CORTE || this == CORTE_E_BARBA || this == NEVOU || this == LUZES;
    }
}
