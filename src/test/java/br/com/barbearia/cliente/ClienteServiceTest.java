package br.com.barbearia.cliente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import br.com.barbearia.comum.ConflitoException;
import br.com.barbearia.comum.RecursoNaoEncontradoException;
import org.junit.jupiter.api.Test;

class ClienteServiceTest {

    private final ClienteRepository repository = mock(ClienteRepository.class);
    private final ClienteService service = new ClienteService(repository);

    @Test
    void guardaTelefoneSoComDigitos() {
        when(repository.save(any(Cliente.class))).thenAnswer(chamada -> chamada.getArgument(0));

        ClienteResponse criado = service.cadastrar(new ClienteRequest(" João ", "(21) 99999-1234"));

        assertThat(criado.nome()).isEqualTo("João");
        assertThat(criado.telefone()).isEqualTo("21999991234");
    }

    @Test
    void recusaTelefoneRepetido() {
        when(repository.existsByTelefone("21999991234")).thenReturn(true);

        assertThatThrownBy(() -> service.cadastrar(new ClienteRequest("João", "21999991234")))
                .isInstanceOf(ConflitoException.class);
        verify(repository, never()).save(any(Cliente.class));
    }

    @Test
    void reconheceQuemJaTemCadastroPeloTelefone() {
        Cliente joao = new Cliente("João", "21999991234");
        when(repository.findByTelefone("21999991234")).thenReturn(Optional.of(joao));

        Cliente encontrado = service.encontrarOuCadastrar(new ClienteRequest("Outro nome", "(21) 99999-1234"));

        assertThat(encontrado).isSameAs(joao);
        assertThat(encontrado.getNome()).isEqualTo("João");
        verify(repository, never()).save(any(Cliente.class));
    }

    @Test
    void avisaQuandoNaoEncontra() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.buscar(99L))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Cliente 99 não encontrado.");
    }
}
