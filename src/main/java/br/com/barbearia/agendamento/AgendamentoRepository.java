package br.com.barbearia.agendamento;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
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

    /** Agendamentos ativos de todos os barbeiros, ou de um só. Inclui os de barbeiros desativados. */
    @Query("""
            SELECT a FROM Agendamento a
            JOIN FETCH a.cliente
            JOIN FETCH a.barbeiro b
            JOIN FETCH a.servico
            WHERE a.status = AGENDADO
              AND a.inicio >= :de
              AND a.inicio < :ate
              AND (:barbeiroId IS NULL OR b.id = :barbeiroId)
            ORDER BY a.inicio, b.nome, a.id
            """)
    List<Agendamento> buscarAgenda(Long barbeiroId, LocalDateTime de, LocalDateTime ate);

    /** Agendamentos ativos de todos os barbeiros, sem data final. */
    @Query("""
            SELECT a FROM Agendamento a
            JOIN FETCH a.cliente
            JOIN FETCH a.barbeiro b
            JOIN FETCH a.servico
            WHERE a.status = AGENDADO
              AND a.inicio >= :de
            ORDER BY a.inicio, b.nome, a.id
            """)
    List<Agendamento> buscarAtivosDesde(LocalDateTime de);

    @Query("""
            SELECT a FROM Agendamento a
            JOIN FETCH a.cliente
            JOIN FETCH a.barbeiro
            JOIN FETCH a.servico
            ORDER BY a.id DESC
            """)
    List<Agendamento> buscarUltimos(Limit limite);

    /** Código e telefone na mesma consulta: se um dos dois não bater, não vem nada. */
    @Query("""
            SELECT a FROM Agendamento a
            JOIN FETCH a.barbeiro
            JOIN FETCH a.servico
            WHERE a.codigoResumo = :codigoResumo
              AND a.cliente.telefone = :telefone
            """)
    Optional<Agendamento> buscarPeloCodigo(String codigoResumo, String telefone);
}
