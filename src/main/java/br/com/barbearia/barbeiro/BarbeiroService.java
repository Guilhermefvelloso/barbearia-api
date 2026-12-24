package br.com.barbearia.barbeiro;

import java.util.List;

import br.com.barbearia.comum.RecursoNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class BarbeiroService {

    private final BarbeiroRepository repository;

    public BarbeiroService(BarbeiroRepository repository) {
        this.repository = repository;
    }

    public List<BarbeiroResponse> listarAtivos() {
        return repository.findByAtivoTrueOrderByNomeAsc().stream().map(BarbeiroResponse::de).toList();
    }

    public BarbeiroResponse buscar(Long id) {
        return BarbeiroResponse.de(encontrar(id));
    }

    @Transactional
    public BarbeiroResponse cadastrar(BarbeiroRequest dados) {
        Barbeiro barbeiro = new Barbeiro(dados.nome().strip(), dados.inicioExpediente(), dados.fimExpediente());
        return BarbeiroResponse.de(repository.save(barbeiro));
    }

    @Transactional
    public BarbeiroResponse atualizar(Long id, BarbeiroRequest dados) {
        Barbeiro barbeiro = encontrar(id);
        barbeiro.atualizar(dados.nome().strip(), dados.inicioExpediente(), dados.fimExpediente());
        return BarbeiroResponse.de(barbeiro);
    }

    /** Desativa em vez de apagar, para não perder o histórico de agendamentos. */
    @Transactional
    public void desativar(Long id) {
        encontrar(id).desativar();
    }

    private Barbeiro encontrar(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Barbeiro %d não encontrado.".formatted(id)));
    }
}
