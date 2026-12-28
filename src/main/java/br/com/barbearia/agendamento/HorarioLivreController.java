package br.com.barbearia.agendamento;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Agendamentos")
@RestController
@RequestMapping("/barbeiros/{id}")
public class HorarioLivreController {

    private final AgendamentoService service;

    public HorarioLivreController(AgendamentoService service) {
        this.service = service;
    }

    @GetMapping("/horarios-livres")
    public List<HorarioLivreResponse> listar(@PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
            @RequestParam Long servicoId,
            @RequestParam(defaultValue = "") Set<@NotNull Long> adicionalIds) {
        return service.listarHorariosLivres(id, data, servicoId, adicionalIds);
    }

    /** Os dias do período que ainda têm algum horário livre, com o inicial e o final incluídos. */
    @GetMapping("/dias-livres")
    public List<LocalDate> listarDias(@PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam Long servicoId,
            @RequestParam(defaultValue = "") Set<@NotNull Long> adicionalIds) {
        return service.listarDiasLivres(id, de, ate, servicoId, adicionalIds);
    }

    /** Os dias do período em que o barbeiro não atende. Não diz o motivo, que é só da barbearia. */
    @GetMapping("/dias-fechados")
    public List<LocalDate> listarDiasFechados(@PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        return service.listarDiasFechados(id, de, ate);
    }
}
