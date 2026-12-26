package br.com.barbearia.agendamento;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Para o cliente ver e cancelar o próprio agendamento, com o código e o telefone. */
@Tag(name = "Meu horário")
@RestController
@RequestMapping("/meu-horario")
public class MeuHorarioController {

    private final AgendamentoService service;
    private final LimiteDeTentativas limite;

    public MeuHorarioController(AgendamentoService service, LimiteDeTentativas limite) {
        this.service = service;
        this.limite = limite;
    }

    @PostMapping
    public MeuHorarioResponse ver(@Valid @RequestBody MeuHorarioRequest dados, HttpServletRequest pedido) {
        return limite.limitar(pedido.getRemoteAddr(), () -> service.verPeloCodigo(dados));
    }

    @PostMapping("/cancelar")
    public MeuHorarioResponse cancelar(@Valid @RequestBody MeuHorarioRequest dados, HttpServletRequest pedido) {
        return limite.limitar(pedido.getRemoteAddr(), () -> service.cancelarPeloCodigo(dados));
    }
}
