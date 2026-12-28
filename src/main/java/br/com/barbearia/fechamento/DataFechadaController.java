package br.com.barbearia.fechamento;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Datas fechadas")
@RestController
@RequestMapping("/datas-fechadas")
public class DataFechadaController {

    private final DataFechadaService service;

    public DataFechadaController(DataFechadaService service) {
        this.service = service;
    }

    /** As de hoje em diante. */
    @GetMapping
    public List<DataFechadaResponse> listar() {
        return service.listar();
    }

    /** Quem já estava marcado continua marcado, e aparece em /agendamentos/em-dias-fechados. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataFechadaResponse fechar(@Valid @RequestBody DataFechadaRequest dados) {
        return service.fechar(dados);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reabrir(@PathVariable Long id) {
        service.reabrir(id);
    }
}
