package br.com.barbearia.servico;

import java.util.List;

import br.com.barbearia.comum.RecursoNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ServicoService {

    private final ServicoRepository repository;

    public ServicoService(ServicoRepository repository) {
        this.repository = repository;
    }

    public List<ServicoResponse> listarAtivos() {
        return repository.findByAtivoTrueOrderByNomeAsc().stream().map(ServicoResponse::de).toList();
    }

    public ServicoResponse buscar(Long id) {
        return ServicoResponse.de(encontrar(id));
    }

    @Transactional
    public ServicoResponse cadastrar(ServicoRequest dados) {
        Servico servico = new Servico(dados.nome().strip(), dados.duracaoMinutos(), dados.preco());
        return ServicoResponse.de(repository.save(servico));
    }

    @Transactional
    public ServicoResponse atualizar(Long id, ServicoRequest dados) {
        Servico servico = encontrar(id);
        servico.atualizar(dados.nome().strip(), dados.duracaoMinutos(), dados.preco());
        return ServicoResponse.de(servico);
    }

    /** Desativa em vez de apagar, para não perder o histórico de agendamentos. */
    @Transactional
    public void desativar(Long id) {
        encontrar(id).desativar();
    }

    private Servico encontrar(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Serviço %d não encontrado.".formatted(id)));
    }
}
