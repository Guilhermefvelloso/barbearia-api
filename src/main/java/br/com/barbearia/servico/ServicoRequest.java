package br.com.barbearia.servico;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ServicoRequest(
        @Schema(example = "Corte")
        @NotBlank(message = "Informe o nome")
        @Size(max = 100, message = "Use no máximo 100 caracteres")
        String nome,

        @Schema(example = "30")
        @NotNull(message = "Informe a duração em minutos")
        @Min(value = 5, message = "A duração mínima é de 5 minutos")
        @Max(value = 480, message = "A duração máxima é de 480 minutos")
        Integer duracaoMinutos,

        @Schema(example = "45.00")
        @NotNull(message = "Informe o preço")
        @DecimalMin(value = "0.00", message = "O preço não pode ser negativo")
        @Digits(integer = 8, fraction = 2, message = "Use no máximo 2 casas decimais")
        BigDecimal preco,

        @Schema(example = "CORTE")
        @NotNull(message = "Escolha o desenho")
        Desenho desenho) {
}
