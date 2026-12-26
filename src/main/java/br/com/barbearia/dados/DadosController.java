package br.com.barbearia.dados;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Barbearia")
@RestController
@RequestMapping("/barbearia")
public class DadosController {

    private final DadosDaBarbearia dados;

    public DadosController(DadosDaBarbearia dados) {
        this.dados = dados;
    }

    /** Só os dados preenchidos na configuração. */
    @GetMapping
    public DadosDaBarbearia mostrar() {
        return dados;
    }
}
