package br.com.barbearia.fechamento;

import java.time.LocalDate;

import br.com.barbearia.barbeiro.Barbeiro;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Um feriado ou uma folga. */
@Entity
@Table(name = "datas_fechadas")
public class DataFechada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate data;

    /** Vazio quando a data vale para a barbearia toda. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "barbeiro_id")
    private Barbeiro barbeiro;

    @Column(length = 100)
    private String motivo;

    protected DataFechada() {
        // Exigido pelo JPA
    }

    public DataFechada(LocalDate data, Barbeiro barbeiro, String motivo) {
        this.data = data;
        this.barbeiro = barbeiro;
        this.motivo = motivo;
    }

    boolean valePara(Barbeiro outro, LocalDate dia) {
        return data.equals(dia) && (barbeiro == null || barbeiro.getId().equals(outro.getId()));
    }

    public Long getId() {
        return id;
    }

    public LocalDate getData() {
        return data;
    }

    public Barbeiro getBarbeiro() {
        return barbeiro;
    }

    public String getMotivo() {
        return motivo;
    }
}
