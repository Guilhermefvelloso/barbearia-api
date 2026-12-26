package br.com.barbearia.barbeiro;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import br.com.barbearia.comum.RecursoNaoEncontradoException;
import br.com.barbearia.comum.RegraNegocioException;
import br.com.barbearia.servico.Servico;
import br.com.barbearia.servico.ServicoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class BarbeiroService {

    private final BarbeiroRepository repository;
    private final ServicoService servicoService;

    public BarbeiroService(BarbeiroRepository repository, ServicoService servicoService) {
        this.repository = repository;
        this.servicoService = servicoService;
    }

    public List<BarbeiroResponse> listar(boolean ativo) {
        return repository.findByAtivoOrderByNomeAsc(ativo).stream().map(BarbeiroResponse::de).toList();
    }

    public BarbeiroResponse buscar(Long id) {
        return BarbeiroResponse.de(encontrar(id));
    }

    @Transactional
    public BarbeiroResponse cadastrar(BarbeiroRequest dados) {
        Barbeiro barbeiro = new Barbeiro(dados.nome().strip(), dados.inicioExpediente(), dados.fimExpediente(),
                servicosEscolhidos(dados));
        return BarbeiroResponse.de(repository.save(barbeiro));
    }

    @Transactional
    public BarbeiroResponse atualizar(Long id, BarbeiroRequest dados) {
        Barbeiro barbeiro = encontrar(id);
        barbeiro.atualizar(dados.nome().strip(), dados.inicioExpediente(), dados.fimExpediente(),
                servicosEscolhidos(dados));
        return BarbeiroResponse.de(barbeiro);
    }

    /** Desativa em vez de apagar, para não perder o histórico de agendamentos. */
    @Transactional
    public void desativar(Long id) {
        encontrar(id).desativar();
    }

    @Transactional
    public BarbeiroResponse reativar(Long id) {
        Barbeiro barbeiro = encontrar(id);
        barbeiro.reativar();
        return BarbeiroResponse.de(barbeiro);
    }

    public Barbeiro encontrar(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Barbeiro %d não encontrado.".formatted(id)));
    }

    private Set<Servico> servicosEscolhidos(BarbeiroRequest dados) {
        Set<Servico> escolhidos = new HashSet<>();
        for (Long id : dados.servicoIds()) {
            Servico servico = servicoService.encontrar(id);
            if (!servico.isAtivo()) {
                throw new RegraNegocioException("O serviço %s está desativado.".formatted(servico.getNome()));
            }
            escolhidos.add(servico);
        }
        return escolhidos;
    }
}
