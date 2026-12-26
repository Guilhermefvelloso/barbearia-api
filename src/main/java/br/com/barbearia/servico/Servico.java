package br.com.barbearia.servico;

import java.math.BigDecimal;
import java.text.Collator;
import java.util.Comparator;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Um serviço oferecido pela barbearia, como corte ou barba. */
@Entity
@Table(name = "servicos")
public class Servico {

    public static final Comparator<Servico> POR_NOME =
            Comparator.comparing(Servico::getNome, Collator.getInstance(Locale.of("pt", "BR")));

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(name = "duracao_minutos", nullable = false)
    private int duracaoMinutos;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal preco;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Desenho desenho;

    @Column(nullable = false)
    private boolean ativo = true;

    protected Servico() {
        // Exigido pelo JPA
    }

    public Servico(String nome, int duracaoMinutos, BigDecimal preco, Desenho desenho) {
        atualizar(nome, duracaoMinutos, preco, desenho);
    }

    public void atualizar(String nome, int duracaoMinutos, BigDecimal preco, Desenho desenho) {
        this.nome = nome;
        this.duracaoMinutos = duracaoMinutos;
        this.preco = preco;
        this.desenho = desenho;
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

    public int getDuracaoMinutos() {
        return duracaoMinutos;
    }

    public BigDecimal getPreco() {
        return preco;
    }

    public Desenho getDesenho() {
        return desenho;
    }

    public boolean isAtivo() {
        return ativo;
    }
}
