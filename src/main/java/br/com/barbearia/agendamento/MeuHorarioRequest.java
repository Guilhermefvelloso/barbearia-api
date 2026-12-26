package br.com.barbearia.agendamento;

import br.com.barbearia.cliente.Telefone;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Vai no corpo do pedido, e não no endereço, para o código não ficar no histórico do navegador nem nos logs. */
public record MeuHorarioRequest(
        @Schema(example = "ABCDE-FGHJK")
        @NotBlank(message = "Informe o código")
        @Size(max = 30, message = "O código tem 10 letras e números")
        String codigo,

        @Schema(example = "(21) 99999-1234")
        @NotBlank(message = "Informe o telefone")
        @Pattern(regexp = Telefone.FORMATO, message = Telefone.DICA)
        String telefone) {
}
