package br.com.barbearia.barbeiro;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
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
        List<Servico> combos = servicoService.encontrarCombos();
        return repository.findByAtivoOrderByNomeAsc(ativo).stream()
                .map(barbeiro -> BarbeiroResponse.de(barbeiro, combos)).toList();
    }

    public BarbeiroResponse buscar(Long id) {
        return responder(encontrar(id));
    }

    @Transactional
    public BarbeiroResponse cadastrar(BarbeiroRequest dados) {
        Barbeiro barbeiro = new Barbeiro(dados.nome().strip(), dados.inicioExpediente(), dados.fimExpediente(),
                dados.dias(), servicosEscolhidos(dados));
        return responder(repository.save(barbeiro));
    }

    @Transactional
    public BarbeiroResponse atualizar(Long id, BarbeiroRequest dados) {
        Barbeiro barbeiro = encontrarParaMudar(id);
        barbeiro.atualizar(dados.nome().strip(), dados.inicioExpediente(), dados.fimExpediente(), dados.dias(),
                servicosEscolhidos(dados));
        return responder(barbeiro);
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
        return responder(barbeiro);
    }

    public Barbeiro encontrar(Long id) {
        return exigir(repository.findById(id), id);
    }

    /** Até a transação terminar, os dias e o expediente dele não mudam. */
    @Transactional
    public Barbeiro encontrarParaAgendar(Long id) {
        return exigir(repository.buscarParaAgendar(id), id);
    }

    /** Até a transação terminar, ninguém agenda com ele. Assim, nenhum horário entra num dia que está fechando. */
    @Transactional
    public Barbeiro encontrarParaMudar(Long id) {
        return exigir(repository.buscarParaMudar(id), id);
    }

    /** O mesmo, para uma data que fecha para a barbearia toda. */
    @Transactional
    public void travarTodos() {
        repository.buscarTodosParaMudar();
    }

    private BarbeiroResponse responder(Barbeiro barbeiro) {
        return BarbeiroResponse.de(barbeiro, servicoService.encontrarCombos());
    }

    private static Barbeiro exigir(Optional<Barbeiro> barbeiro, Long id) {
        return barbeiro.orElseThrow(
                () -> new RecursoNaoEncontradoException("Barbeiro %d não encontrado.".formatted(id)));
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
