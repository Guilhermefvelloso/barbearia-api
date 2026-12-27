package br.com.barbearia.acesso;

import io.swagger.v3.oas.annotations.media.Schema;

public record SessaoResponse(@Schema(description = "Se quem pergunta entrou na área da barbearia") boolean entrou) {
}
