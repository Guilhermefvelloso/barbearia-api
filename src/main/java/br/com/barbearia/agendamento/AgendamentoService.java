package br.com.barbearia.agendamento;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import br.com.barbearia.barbeiro.Barbeiro;
import br.com.barbearia.barbeiro.BarbeiroService;
import br.com.barbearia.cliente.Cliente;
import br.com.barbearia.cliente.ClienteService;
import br.com.barbearia.comum.ConflitoException;
import br.com.barbearia.comum.RecursoNaoEncontradoException;
import br.com.barbearia.comum.RegraNegocioException;
import br.com.barbearia.servico.Servico;
import br.com.barbearia.servico.ServicoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AgendamentoService {

    private static final int INTERVALO_MINUTOS = 15;

    private final AgendamentoRepository repository;
    private final ClienteService clienteService;
    private final BarbeiroService barbeiroService;
    private final ServicoService servicoService;
    private final Clock relogio;

    public AgendamentoService(AgendamentoRepository repository, ClienteService clienteService,
            BarbeiroService barbeiroService, ServicoService servicoService, Clock relogio) {
        this.repository = repository;
        this.clienteService = clienteService;
        this.barbeiroService = barbeiroService;
        this.servicoService = servicoService;
        this.relogio = relogio;
    }

    /** Só os ativos. Um cancelado continua disponível na busca por id. */
    public List<AgendamentoResponse> listarDoDia(Long barbeiroId, LocalDate data) {
        return agendaDoDia(barbeiroId, data).stream().map(AgendamentoResponse::de).toList();
    }

    public AgendamentoResponse buscar(Long id) {
        return AgendamentoResponse.de(encontrar(id));
    }

    @Transactional
    public AgendamentoResponse agendar(AgendamentoRequest dados) {
        Cliente cliente = clienteService.encontrar(dados.clienteId());
        Barbeiro barbeiro = barbeiroService.encontrar(dados.barbeiroId());
        Servico servico = servicoService.encontrar(dados.servicoId());
        exigirAtivos(barbeiro, servico);

        Agendamento novo = new Agendamento(cliente, barbeiro, servico, dados.inicio());
        LocalDate dia = novo.getInicio().toLocalDate();

        if (novo.getInicio().isBefore(LocalDateTime.now(relogio))) {
            throw new RegraNegocioException("Esse horário já passou.");
        }
        if (!cabeNoExpediente(barbeiro, dia, novo.getInicio(), novo.getFim())) {
            throw new RegraNegocioException("O atendimento precisa caber no expediente do barbeiro, das %s às %s."
                    .formatted(barbeiro.getInicioExpediente(), barbeiro.getFimExpediente()));
        }
        if (!estaLivre(agendaDoDia(dados.barbeiroId(), dia), novo.getInicio(), novo.getFim())) {
            throw new ConflitoException("O barbeiro já tem um agendamento nesse horário.");
        }
        // Se outro pedido ocupar o horário neste instante, quem recusa é a restrição do banco
        return AgendamentoResponse.de(repository.save(novo));
    }

    @Transactional
    public AgendamentoResponse cancelar(Long id) {
        Agendamento agendamento = encontrar(id);
        agendamento.cancelar();
        return AgendamentoResponse.de(agendamento);
    }

    public List<HorarioLivreResponse> listarHorariosLivres(Long barbeiroId, LocalDate data, Long servicoId) {
        Barbeiro barbeiro = barbeiroService.encontrar(barbeiroId);
        Servico servico = servicoService.encontrar(servicoId);
        exigirAtivos(barbeiro, servico);

        List<Agendamento> agenda = agendaDoDia(barbeiroId, data);
        LocalDateTime agora = LocalDateTime.now(relogio);

        return Stream.iterate(data.atTime(barbeiro.getInicioExpediente()),
                        inicio -> inicio.plusMinutes(INTERVALO_MINUTOS))
                .map(inicio -> new HorarioLivreResponse(inicio, inicio.plusMinutes(servico.getDuracaoMinutos())))
                .takeWhile(horario -> cabeNoExpediente(barbeiro, data, horario.inicio(), horario.fim()))
                .filter(horario -> !horario.inicio().isBefore(agora))
                .filter(horario -> estaLivre(agenda, horario.inicio(), horario.fim()))
                .toList();
    }

    private List<Agendamento> agendaDoDia(Long barbeiroId, LocalDate dia) {
        return repository.buscarAtivos(barbeiroId, dia.atStartOfDay(), dia.plusDays(1).atStartOfDay());
    }

    private boolean estaLivre(List<Agendamento> agenda, LocalDateTime inicio, LocalDateTime fim) {
        return agenda.stream().noneMatch(agendamento -> agendamento.sobrepoe(inicio, fim));
    }

    /** Compara com data e hora, porque um atendimento que passa da meia-noite termina "mais cedo" no relógio. */
    private boolean cabeNoExpediente(Barbeiro barbeiro, LocalDate dia, LocalDateTime inicio, LocalDateTime fim) {
        return !inicio.isBefore(dia.atTime(barbeiro.getInicioExpediente()))
                && !fim.isAfter(dia.atTime(barbeiro.getFimExpediente()));
    }

    private void exigirAtivos(Barbeiro barbeiro, Servico servico) {
        if (!barbeiro.isAtivo()) {
            throw new RegraNegocioException("Esse barbeiro está desativado.");
        }
        if (!servico.isAtivo()) {
            throw new RegraNegocioException("Esse serviço está desativado.");
        }
    }

    private Agendamento encontrar(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Agendamento %d não encontrado.".formatted(id)));
    }
}
