package br.com.barbearia.cliente;

import java.util.List;

import br.com.barbearia.comum.ConflitoException;
import br.com.barbearia.comum.RecursoNaoEncontradoException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ClienteService {

    static final int POR_PAGINA = 1000;

    private final ClienteRepository repository;

    public ClienteService(ClienteRepository repository) {
        this.repository = repository;
    }

    public List<ClienteResponse> listar(int pagina) {
        return repository.findAllByOrderByNomeAscIdAsc(PageRequest.of(pagina - 1, POR_PAGINA)).stream()
                .map(ClienteResponse::de).toList();
    }

    public ClienteResponse buscar(Long id) {
        return ClienteResponse.de(encontrar(id));
    }

    @Transactional
    public ClienteResponse cadastrar(ClienteRequest dados) {
        String telefone = dados.telefoneSoComDigitos();
        if (repository.existsByTelefone(telefone)) {
            throw telefoneRepetido();
        }
        return ClienteResponse.de(repository.save(new Cliente(dados.nome().strip(), telefone)));
    }

    @Transactional
    public ClienteResponse atualizar(Long id, ClienteRequest dados) {
        Cliente cliente = encontrar(id);
        String telefone = dados.telefoneSoComDigitos();
        if (repository.existsByTelefoneAndIdNot(telefone, id)) {
            throw telefoneRepetido();
        }
        // Dentro da transação, o JPA salva a alteração sozinho
        cliente.atualizar(dados.nome().strip(), telefone);
        return ClienteResponse.de(cliente);
    }

    @Transactional
    public void excluir(Long id) {
        repository.delete(encontrar(id));
    }

    /**
     * Reconhece pelo telefone quem já tem cadastro. O nome guardado não muda, porque qualquer pessoa
     * pode digitar o telefone de outra.
     */
    @Transactional
    public Cliente encontrarOuCadastrar(ClienteRequest dados) {
        String telefone = dados.telefoneSoComDigitos();
        return repository.findByTelefone(telefone)
                .orElseGet(() -> repository.save(new Cliente(dados.nome().strip(), telefone)));
    }

    public Cliente encontrar(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Cliente %d não encontrado.".formatted(id)));
    }

    private ConflitoException telefoneRepetido() {
        return new ConflitoException("Já existe um cliente com esse telefone.");
    }
}
