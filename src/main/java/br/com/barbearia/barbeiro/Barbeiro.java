package br.com.barbearia.barbeiro;

import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;

import br.com.barbearia.comum.RegraNegocioException;
import br.com.barbearia.servico.Servico;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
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

    @ManyToMany
    @JoinTable(name = "barbeiros_servicos",
            joinColumns = @JoinColumn(name = "barbeiro_id"),
            inverseJoinColumns = @JoinColumn(name = "servico_id"))
    private Set<Servico> servicos = new HashSet<>();

    protected Barbeiro() {
        // Exigido pelo JPA
    }

    public Barbeiro(String nome, LocalTime inicioExpediente, LocalTime fimExpediente, Set<Servico> servicos) {
        atualizar(nome, inicioExpediente, fimExpediente, servicos);
    }

    /** Um serviço desativado continua ligado ao barbeiro, para voltar junto se for reativado. */
    public void atualizar(String nome, LocalTime inicioExpediente, LocalTime fimExpediente, Set<Servico> servicos) {
        if (!fimExpediente.isAfter(inicioExpediente)) {
            throw new RegraNegocioException("O fim do expediente precisa ser depois do início.");
        }
        this.nome = nome;
        this.inicioExpediente = inicioExpediente;
        this.fimExpediente = fimExpediente;
        this.servicos.removeIf(servico -> servico.isAtivo() && !servicos.contains(servico));
        this.servicos.addAll(servicos);
    }

    public boolean faz(Servico servico) {
        return servicos.contains(servico);
    }

    public void desativar() {
        this.ativo = false;
    }

    public void reativar() {
        this.ativo = true;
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

    public Set<Servico> getServicos() {
        return servicos;
    }
}
