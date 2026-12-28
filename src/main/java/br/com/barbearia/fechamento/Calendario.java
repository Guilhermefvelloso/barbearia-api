package br.com.barbearia.fechamento;

import java.time.LocalDate;
import java.util.List;

import br.com.barbearia.barbeiro.Barbeiro;

/** Junta os dias da semana de cada barbeiro com as datas fechadas de um período. */
public record Calendario(List<DataFechada> fechadas) {

    public boolean atende(Barbeiro barbeiro, LocalDate dia) {
        return barbeiro.trabalhaEm(dia) && fechadas.stream().noneMatch(fechada -> fechada.valePara(barbeiro, dia));
    }
}
