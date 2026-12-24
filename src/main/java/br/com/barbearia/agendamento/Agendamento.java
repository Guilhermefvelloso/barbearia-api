package br.com.barbearia.agendamento;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import br.com.barbearia.barbeiro.Barbeiro;
import br.com.barbearia.cliente.Cliente;
import br.com.barbearia.comum.ConflitoException;
import br.com.barbearia.servico.Servico;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "agendamentos")
public class Agendamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "barbeiro_id", nullable = false)
    private Barbeiro barbeiro;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "servico_id", nullable = false)
    private Servico servico;

    @Column(nullable = false)
    private LocalDateTime inicio;

    @Column(nullable = false)
    private LocalDateTime fim;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal preco;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusAgendamento status = StatusAgendamento.AGENDADO;

    protected Agendamento() {
        // Exigido pelo JPA
    }

    /** Copia a duração e o preço do serviço, para uma mudança futura nele não alterar o que foi combinado. */
    public Agendamento(Cliente cliente, Barbeiro barbeiro, Servico servico, LocalDateTime inicio) {
        this.cliente = cliente;
        this.barbeiro = barbeiro;
        this.servico = servico;
        this.inicio = inicio;
        this.fim = inicio.plusMinutes(servico.getDuracaoMinutos());
        this.preco = servico.getPreco();
    }

    /** Horários encostados não se sobrepõem: um pode começar na hora em que o outro termina. */
    public boolean sobrepoe(LocalDateTime outroInicio, LocalDateTime outroFim) {
        return inicio.isBefore(outroFim) && fim.isAfter(outroInicio);
    }

    public void cancelar() {
        if (status == StatusAgendamento.CANCELADO) {
            throw new ConflitoException("O agendamento já está cancelado.");
        }
        this.status = StatusAgendamento.CANCELADO;
    }

    public Long getId() {
        return id;
    }

    public Cliente getCliente() {
        return cliente;
    }

    public Barbeiro getBarbeiro() {
        return barbeiro;
    }

    public Servico getServico() {
        return servico;
    }

    public LocalDateTime getInicio() {
        return inicio;
    }

    public LocalDateTime getFim() {
        return fim;
    }

    public BigDecimal getPreco() {
        return preco;
    }

    public StatusAgendamento getStatus() {
        return status;
    }
}
