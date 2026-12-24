package br.com.barbearia.barbeiro;

import java.time.LocalTime;

import br.com.barbearia.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "barbeiros")
public class Barbeiro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(name = "inicio_expediente", nullable = false)
    private LocalTime inicioExpediente;

    @Column(name = "fim_expediente", nullable = false)
    private LocalTime fimExpediente;

    @Column(nullable = false)
    private boolean ativo = true;

    protected Barbeiro() {
        // Exigido pelo JPA
    }

    public Barbeiro(String nome, LocalTime inicioExpediente, LocalTime fimExpediente) {
        atualizar(nome, inicioExpediente, fimExpediente);
    }

    public void atualizar(String nome, LocalTime inicioExpediente, LocalTime fimExpediente) {
        if (!fimExpediente.isAfter(inicioExpediente)) {
            throw new RegraNegocioException("O fim do expediente precisa ser depois do início.");
        }
        this.nome = nome;
        this.inicioExpediente = inicioExpediente;
        this.fimExpediente = fimExpediente;
    }

    public void desativar() {
        this.ativo = false;
    }

    public Long getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public LocalTime getInicioExpediente() {
        return inicioExpediente;
    }

    public LocalTime getFimExpediente() {
        return fimExpediente;
    }

    public boolean isAtivo() {
        return ativo;
    }
}
