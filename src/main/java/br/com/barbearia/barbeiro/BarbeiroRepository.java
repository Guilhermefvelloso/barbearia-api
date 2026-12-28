package br.com.barbearia.barbeiro;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface BarbeiroRepository extends JpaRepository<Barbeiro, Long> {

    /** Já traz os serviços, para não consultar os de cada barbeiro. */
    @EntityGraph(attributePaths = "servicos")
    List<Barbeiro> findByAtivoOrderByNomeAsc(boolean ativo);

    /** Vários podem agendar ao mesmo tempo, mas ninguém muda o cadastro até eles terminarem. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT b FROM Barbeiro b WHERE b.id = :id")
    Optional<Barbeiro> buscarParaAgendar(Long id);

    /** Espera os agendamentos em andamento, e os próximos esperam a mudança. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Barbeiro b WHERE b.id = :id")
    Optional<Barbeiro> buscarParaMudar(Long id);

    /** Sempre na mesma ordem, para duas mudanças não travarem uma à outra. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Barbeiro b ORDER BY b.id")
    List<Barbeiro> buscarTodosParaMudar();
}
