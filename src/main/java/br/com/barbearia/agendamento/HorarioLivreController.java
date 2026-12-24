package br.com.barbearia.agendamento;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Agendamentos")
@RestController
@RequestMapping("/barbeiros/{id}/horarios-livres")
public class HorarioLivreController {

    private final AgendamentoService service;

    public HorarioLivreController(AgendamentoService service) {
        this.service = service;
    }

    @GetMapping
    public List<HorarioLivreResponse> listar(@PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
            @RequestParam Long servicoId) {
        return service.listarHorariosLivres(id, data, servicoId);
    }
}
