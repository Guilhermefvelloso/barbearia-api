package br.com.barbearia.agendamento;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AgendamentoRepository extends JpaRepository<Agendamento, Long> {

    /** Agendamentos ativos que começam no período. Já traz os nomes, para não consultar um por um. */
    @Query("""
            SELECT a FROM Agendamento a
            JOIN FETCH a.cliente
            JOIN FETCH a.barbeiro
            JOIN FETCH a.servico
            WHERE a.barbeiro.id = :barbeiroId
              AND a.status = AGENDADO
              AND a.inicio >= :de
              AND a.inicio < :ate
            ORDER BY a.inicio
            """)
    List<Agendamento> buscarAtivos(Long barbeiroId, LocalDateTime de, LocalDateTime ate);
}
