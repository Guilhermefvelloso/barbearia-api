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

    public List<ServicoResponse> listar(boolean ativo) {
        return repository.findByAtivoOrderByNomeAsc(ativo).stream().map(ServicoResponse::de).toList();
    }

    public ServicoResponse buscar(Long id) {
        return ServicoResponse.de(encontrar(id));
    }

    @Transactional
    public ServicoResponse cadastrar(ServicoRequest dados) {
        Servico servico = new Servico(dados.nome().strip(), dados.duracaoMinutos(), dados.preco(), dados.desenho());
        return ServicoResponse.de(repository.save(servico));
    }

    @Transactional
    public ServicoResponse atualizar(Long id, ServicoRequest dados) {
        Servico servico = encontrar(id);
        servico.atualizar(dados.nome().strip(), dados.duracaoMinutos(), dados.preco(), dados.desenho());
        return ServicoResponse.de(servico);
    }

    /** Desativa em vez de apagar, para não perder o histórico de agendamentos. */
    @Transactional
    public void desativar(Long id) {
        encontrar(id).desativar();
    }

    @Transactional
    public ServicoResponse reativar(Long id) {
        Servico servico = encontrar(id);
        servico.reativar();
        return ServicoResponse.de(servico);
    }

    /** Os serviços de corte e barba em oferta. Quem faz os dois separados também faz estes. */
    public List<Servico> encontrarCombos() {
        return repository.findByDesenhoAndAtivoTrue(Desenho.CORTE_E_BARBA);
    }

    public Servico encontrar(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Serviço %d não encontrado.".formatted(id)));
    }
}
