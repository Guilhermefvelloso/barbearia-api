package br.com.barbearia.agendamento;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "agendamentos")
public class Agendamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    /** O nome escrito ao agendar pelo telefone, que pode ser outro no cadastro. Nem todo agendamento tem. */
    @Column(name = "nome_digitado", length = 100)
    private String nomeDigitado;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "barbeiro_id", nullable = false)
    private Barbeiro barbeiro;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "servico_id", nullable = false)
    private Servico servico;

    /** Em grupos, para uma lista de agendamentos não fazer uma consulta por linha. */
    @ManyToMany
    @JoinTable(name = "agendamentos_adicionais",
            joinColumns = @JoinColumn(name = "agendamento_id"),
            inverseJoinColumns = @JoinColumn(name = "servico_id"))
    @BatchSize(size = 50)
    private Set<Servico> adicionais = new HashSet<>();

    @Column(nullable = false)
    private LocalDateTime inicio;

    @Column(nullable = false)
    private LocalDateTime fim;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal preco;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusAgendamento status = StatusAgendamento.AGENDADO;

    /** Vazio em quem agendou antes de o código existir. */
    @Column(name = "codigo_resumo", length = 64, unique = true)
    private String codigoResumo;

    protected Agendamento() {
        // Exigido pelo JPA
    }

    /**
     * O primeiro serviço é o principal e os outros são adicionais. Guarda a soma das durações e dos preços,
     * para uma mudança futura nos serviços não alterar o que foi combinado.
     */
    public Agendamento(Cliente cliente, String nomeDigitado, Barbeiro barbeiro, List<Servico> servicos,
            LocalDateTime inicio, String codigo) {
        this.cliente = cliente;
        this.nomeDigitado = nomeDigitado;
        this.barbeiro = barbeiro;
        this.servico = servicos.getFirst();
        this.adicionais.addAll(servicos.subList(1, servicos.size()));
        this.inicio = inicio;
        this.fim = inicio.plusMinutes(somarMinutos(servicos));
        this.preco = servicos.stream().map(Servico::getPreco).reduce(BigDecimal.ZERO, BigDecimal::add);
        this.codigoResumo = Codigo.resumir(codigo);
    }

    static int somarMinutos(List<Servico> servicos) {
        return servicos.stream().mapToInt(Servico::getDuracaoMinutos).sum();
    }

    /** Horários encostados não se sobrepõem: um pode começar na hora em que o outro termina. */
    public boolean sobrepoe(LocalDateTime outroInicio, LocalDateTime outroFim) {
        return inicio.isBefore(outroFim) && fim.isAfter(outroInicio);
    }

    public boolean comecouAntesDe(LocalDateTime agora) {
        return inicio.isBefore(agora);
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

    /** Como chamar quem marcou este horário. */
    public String getNomeParaContato() {
        return nomeDigitado == null ? cliente.getNome() : nomeDigitado;
    }

    public Barbeiro getBarbeiro() {
        return barbeiro;
    }

    public Servico getServico() {
        return servico;
    }

    public List<Servico> getAdicionais() {
        return adicionais.stream().sorted(Servico.POR_NOME).toList();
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
