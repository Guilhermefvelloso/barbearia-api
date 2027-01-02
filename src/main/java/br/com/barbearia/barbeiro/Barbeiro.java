package br.com.barbearia.barbeiro;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import br.com.barbearia.comum.RegraNegocioException;
import br.com.barbearia.servico.Desenho;
import br.com.barbearia.servico.Servico;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;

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

    /** Os dias da semana em que trabalha. Em grupos, para a lista de barbeiros não consultar os de cada um. */
    @ElementCollection
    @CollectionTable(name = "barbeiros_dias", joinColumns = @JoinColumn(name = "barbeiro_id"))
    @Column(name = "dia", nullable = false, length = 7)
    @Enumerated(EnumType.STRING)
    @BatchSize(size = 50)
    private Set<DiaDaSemana> dias = new HashSet<>();

    protected Barbeiro() {
        // Exigido pelo JPA
    }

    public Barbeiro(String nome, LocalTime inicioExpediente, LocalTime fimExpediente, Set<DiaDaSemana> dias,
            Set<Servico> servicos) {
        atualizar(nome, inicioExpediente, fimExpediente, dias, servicos);
    }

    /** Um serviço desativado continua ligado ao barbeiro, para voltar junto se for reativado. */
    public void atualizar(String nome, LocalTime inicioExpediente, LocalTime fimExpediente, Set<DiaDaSemana> dias,
            Set<Servico> servicos) {
        if (!fimExpediente.isAfter(inicioExpediente)) {
            throw new RegraNegocioException("O fim do expediente precisa ser depois do início.");
        }
        this.nome = nome;
        this.inicioExpediente = inicioExpediente;
        this.fimExpediente = fimExpediente;
        this.dias.retainAll(dias);
        this.dias.addAll(dias);
        this.servicos.removeIf(servico -> servico.isAtivo() && !servicos.contains(servico));
        this.servicos.addAll(servicos);
    }

    /** O que está marcado no cadastro e o que vem incluído. */
    public boolean faz(Servico servico) {
        return servicos.contains(servico) || inclui(servico);
    }

    /** Quem faz corte e faz barba também faz os dois juntos, mesmo sem essa opção marcada. */
    public boolean inclui(Servico servico) {
        return servico.isAtivo() && servico.getDesenho() == Desenho.CORTE_E_BARBA && !servicos.contains(servico)
                && temAtivoDoTipo(Desenho.CORTE) && temAtivoDoTipo(Desenho.BARBA);
    }

    private boolean temAtivoDoTipo(Desenho desenho) {
        return servicos.stream().anyMatch(servico -> servico.isAtivo() && servico.getDesenho() == desenho);
    }

    /** Entre os serviços de corte e barba em oferta, o mais barato que ele faz por menos do que esse valor. */
    public Optional<Servico> comboPorMenosDe(BigDecimal separados, Collection<Servico> combos) {
        return combos.stream()
                .filter(combo -> combo.isAtivo() && combo.getDesenho() == Desenho.CORTE_E_BARBA && faz(combo))
                .filter(combo -> combo.getPreco().compareTo(separados) < 0)
                .min(Comparator.comparing(Servico::getPreco));
    }

    /** Só olha a semana. Os feriados e as folgas ficam no Calendario. */
    public boolean trabalhaEm(LocalDate data) {
        return dias.contains(DiaDaSemana.de(data));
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

    /** De segunda a domingo. */
    public Set<DiaDaSemana> getDias() {
        return dias.isEmpty() ? Set.of() : EnumSet.copyOf(dias);
    }
}
