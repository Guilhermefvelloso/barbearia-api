package br.com.barbearia.cliente;

public record ClienteResponse(Long id, String nome, String telefone) {

    static ClienteResponse de(Cliente cliente) {
        return new ClienteResponse(cliente.getId(), cliente.getNome(), cliente.getTelefone());
    }
}
