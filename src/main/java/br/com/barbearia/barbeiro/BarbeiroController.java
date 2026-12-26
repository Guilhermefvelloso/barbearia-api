package br.com.barbearia.barbeiro;

import java.net.URI;
import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Barbeiros")
@RestController
@RequestMapping("/barbeiros")
public class BarbeiroController {

    private final BarbeiroService service;

    public BarbeiroController(BarbeiroService service) {
        this.service = service;
    }

    @GetMapping
    public List<BarbeiroResponse> listar(@RequestParam(defaultValue = "true") boolean ativo) {
        return service.listar(ativo);
    }

    @GetMapping("/{id}")
    public BarbeiroResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    public ResponseEntity<BarbeiroResponse> cadastrar(@Valid @RequestBody BarbeiroRequest dados) {
        BarbeiroResponse criado = service.cadastrar(dados);
        return ResponseEntity.created(URI.create("/barbeiros/" + criado.id())).body(criado);
    }

    @PutMapping("/{id}")
    public BarbeiroResponse atualizar(@PathVariable Long id, @Valid @RequestBody BarbeiroRequest dados) {
        return service.atualizar(id, dados);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desativar(@PathVariable Long id) {
        service.desativar(id);
    }

    @PatchMapping("/{id}/reativar")
    public BarbeiroResponse reativar(@PathVariable Long id) {
        return service.reativar(id);
    }
}
