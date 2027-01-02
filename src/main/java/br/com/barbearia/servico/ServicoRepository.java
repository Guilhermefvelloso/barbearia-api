package br.com.barbearia.servico;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ServicoRepository extends JpaRepository<Servico, Long> {

    List<Servico> findByAtivoOrderByNomeAsc(boolean ativo);

    List<Servico> findByDesenhoAndAtivoTrue(Desenho desenho);
}
