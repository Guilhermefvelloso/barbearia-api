package br.com.barbearia.barbeiro;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BarbeiroRepository extends JpaRepository<Barbeiro, Long> {

    /** Já traz os serviços, para não consultar os de cada barbeiro. */
    @EntityGraph(attributePaths = "servicos")
    List<Barbeiro> findByAtivoOrderByNomeAsc(boolean ativo);
}
