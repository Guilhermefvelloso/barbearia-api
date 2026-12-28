package br.com.barbearia.fechamento;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import br.com.barbearia.barbeiro.Barbeiro;
import br.com.barbearia.barbeiro.BarbeiroService;
import br.com.barbearia.comum.ConflitoException;
import br.com.barbearia.comum.RecursoNaoEncontradoException;
import br.com.barbearia.comum.RegraNegocioException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DataFechadaService {

    private final DataFechadaRepository repository;
    private final BarbeiroService barbeiroService;
    private final Clock relogio;

    public DataFechadaService(DataFechadaRepository repository, BarbeiroService barbeiroService, Clock relogio) {
        this.repository = repository;
        this.barbeiroService = barbeiroService;
        this.relogio = relogio;
    }

    /** As de hoje em diante. */
    public List<DataFechadaResponse> listar() {
        return repository.buscarDesde(hoje()).stream().map(DataFechadaResponse::de).toList();
    }

    /** Não mexe em quem já estava marcado para esse dia. Quem fecha decide o que fazer com cada um. */
    @Transactional
    public DataFechadaResponse fechar(DataFechadaRequest dados) {
        if (dados.data().isBefore(hoje())) {
            throw new RegraNegocioException("Essa data já passou.");
        }
        Barbeiro barbeiro = travarQuemFecha(dados.barbeiroId());
        if (repository.jaFechada(dados.data(), dados.barbeiroId())) {
            throw new ConflitoException("Essa data já está fechada para %s."
                    .formatted(barbeiro == null ? "a barbearia toda" : barbeiro.getNome()));
        }
        return DataFechadaResponse.de(repository.save(new DataFechada(dados.data(), barbeiro, dados.motivo())));
    }

    @Transactional
    public void reabrir(Long id) {
        repository.delete(repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Data fechada %d não encontrada.".formatted(id))));
    }

    /** Sem o último dia, vale daqui para a frente. */
    public Calendario calendario(LocalDate de, LocalDate ate) {
        return new Calendario(ate == null ? repository.buscarDesde(de) : repository.findByDataBetween(de, ate));
    }

    /** Vazio quando é a barbearia toda. */
    private Barbeiro travarQuemFecha(Long barbeiroId) {
        if (barbeiroId == null) {
            barbeiroService.travarTodos();
            return null;
        }
        return barbeiroService.encontrarParaMudar(barbeiroId);
    }

    private LocalDate hoje() {
        return LocalDate.now(relogio);
    }
}
