package br.com.barbearia.agendamento;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import br.com.barbearia.aviso.EnviadorDeAvisos;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Agendamentos")
@RestController
@RequestMapping("/agendamentos")
public class AgendamentoController {

    private final AgendamentoService service;
    private final EnviadorDeAvisos avisos;

    public AgendamentoController(AgendamentoService service, EnviadorDeAvisos avisos) {
        this.service = service;
        this.avisos = avisos;
    }

    @GetMapping
    public List<AgendamentoResponse> listarDoDia(@RequestParam Long barbeiroId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        return service.listarDoDia(barbeiroId, data);
    }

    /** Com o dia inicial e o final incluídos. Sem barbeiroId, junta todos. */
    @GetMapping("/agenda")
    public AgendaResponse mostrarAgenda(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) Long barbeiroId) {
        return service.mostrarAgenda(de, ate, barbeiroId);
    }

    /** Os que ainda vão começar nos próximos 30 dias. Sem barbeiroId, junta todos. */
    @GetMapping("/proximos")
    public ProximosResponse mostrarProximos(@RequestParam(required = false) Long barbeiroId) {
        return service.mostrarProximos(barbeiroId);
    }

    @GetMapping("/recentes")
    public List<ItemDaAgendaResponse> listarRecentes() {
        return service.listarRecentes();
    }

    /** Os que ainda vão começar num dia que fechou depois de marcados. Nenhum é cancelado sozinho. */
    @GetMapping("/em-dias-fechados")
    public List<ItemDaAgendaResponse> listarEmDiasFechados() {
        return service.listarEmDiasFechados();
    }

    @GetMapping("/{id}")
    public AgendamentoResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    public ResponseEntity<AgendamentoResponse> agendar(@Valid @RequestBody AgendamentoRequest dados) {
        AgendamentoResponse criado = avisos.enviarDepoisDe(() -> service.agendar(dados));
        return ResponseEntity.created(URI.create("/agendamentos/" + criado.id())).body(criado);
    }

    @PostMapping("/por-telefone")
    public ResponseEntity<AgendamentoConfirmadoResponse> agendarPorTelefone(
            @Valid @RequestBody AgendamentoPorTelefoneRequest dados) {
        AgendamentoConfirmadoResponse criado = avisos.enviarDepoisDe(() -> service.agendarPorTelefone(dados));
        return ResponseEntity.created(URI.create("/agendamentos/" + criado.id())).body(criado);
    }

    @PatchMapping("/{id}/cancelar")
    public AgendamentoResponse cancelar(@PathVariable Long id) {
        return avisos.enviarDepoisDe(() -> service.cancelar(id));
    }
}
