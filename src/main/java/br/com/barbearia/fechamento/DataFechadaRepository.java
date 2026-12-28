package br.com.barbearia.fechamento;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface DataFechadaRepository extends JpaRepository<DataFechada, Long> {

    List<DataFechada> findByDataBetween(LocalDate de, LocalDate ate);

    /** Já traz os barbeiros, para não consultar um por um. No mesmo dia, a da barbearia toda vem primeiro. */
    @Query("""
            SELECT f FROM DataFechada f
            LEFT JOIN FETCH f.barbeiro b
            WHERE f.data >= :de
            ORDER BY f.data, b.nome NULLS FIRST, f.id
            """)
    List<DataFechada> buscarDesde(LocalDate de);

    @Query("""
            SELECT count(f) > 0 FROM DataFechada f
            WHERE f.data = :data
              AND (f.barbeiro.id = :barbeiroId OR (:barbeiroId IS NULL AND f.barbeiro IS NULL))
            """)
    boolean jaFechada(LocalDate data, Long barbeiroId);
}
