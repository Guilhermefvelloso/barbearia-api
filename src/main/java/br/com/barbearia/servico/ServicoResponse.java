package br.com.barbearia.servico;

import java.math.BigDecimal;

public record ServicoResponse(Long id, String nome, int duracaoMinutos, BigDecimal preco, boolean ativo) {

    static ServicoResponse de(Servico servico) {
        return new ServicoResponse(servico.getId(), servico.getNome(), servico.getDuracaoMinutos(),
                servico.getPreco(), servico.isAtivo());
    }
}
