package br.com.barbearia.acesso;

import java.security.Principal;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** O site pergunta aqui se mostra Agenda e Cadastros no menu. Quem protege as páginas é o SegurancaConfig. */
@Tag(name = "Sessão")
@RestController
@RequestMapping("/sessao")
public class SessaoController {

    /** Sem login, o Spring Security não informa ninguém. */
    @GetMapping
    public SessaoResponse mostrar(Principal quem) {
        return new SessaoResponse(quem != null);
    }
}
