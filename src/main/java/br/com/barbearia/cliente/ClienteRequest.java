package br.com.barbearia.cliente;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ClienteRequest(
        @Schema(example = "João Silva")
        @NotBlank(message = "Informe o nome")
        @Size(max = 100, message = "Use no máximo 100 caracteres")
        String nome,

        @Schema(example = "(21) 99999-1234")
        @NotBlank(message = "Informe o telefone")
        @Pattern(regexp = "\\(?\\d{2}\\)? ?\\d{4,5}-?\\d{4}", message = "Use DDD + número, como (21) 99999-1234")
        String telefone) {

    /** Guarda só os números, para (21) 99999-1234 e 21999991234 serem o mesmo telefone. */
    String telefoneSoComDigitos() {
        return telefone.replaceAll("\\D", "");
    }
}
