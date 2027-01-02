package br.com.barbearia.agendamento;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import br.com.barbearia.aviso.Aviso;
import br.com.barbearia.aviso.TipoAviso;
import br.com.barbearia.barbeiro.Barbeiro;
import br.com.barbearia.barbeiro.BarbeiroService;
import br.com.barbearia.cliente.Cliente;
import br.com.barbearia.cliente.ClienteService;
import br.com.barbearia.cliente.Telefone;
import br.com.barbearia.comum.ConflitoException;
import br.com.barbearia.comum.RecursoNaoEncontradoException;
import br.com.barbearia.comum.RegraNegocioException;
import br.com.barbearia.fechamento.Calendario;
import br.com.barbearia.fechamento.DataFechadaService;
import br.com.barbearia.servico.Desenho;
import br.com.barbearia.servico.Servico;
import br.com.barbearia.servico.ServicoService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AgendamentoService {

    /** Os horários começam na hora cheia ou na meia hora. O site desenha o pente com o mesmo valor (regras.js). */
    private static final int INTERVALO_MINUTOS = 30;
    private static final int MAXIMO_DE_DIAS = 31;
    /** A Vercel recusa respostas com mais de 4,5 MB. Mesmo com nomes longos e adicionais, estes cabem. */
    static final int MAXIMO_NA_AGENDA = 2500;
    private static final int DIAS_DOS_PROXIMOS = 30;
    private static final Limit RECENTES = Limit.of(50);

    private final AgendamentoRepository repository;
    private final ClienteService clienteService;
    private final BarbeiroService barbeiroService;
    private final ServicoService servicoService;
    private final DataFechadaService dataFechadaService;
    private final Clock relogio;
    private final ApplicationEventPublisher eventos;

    public AgendamentoService(AgendamentoRepository repository, ClienteService clienteService,
            BarbeiroService barbeiroService, ServicoService servicoService, DataFechadaService dataFechadaService,
            Clock relogio, ApplicationEventPublisher eventos) {
        this.repository = repository;
        this.clienteService = clienteService;
        this.barbeiroService = barbeiroService;
        this.servicoService = servicoService;
        this.dataFechadaService = dataFechadaService;
        this.relogio = relogio;
        this.eventos = eventos;
    }

    /** Só os ativos. Um cancelado continua disponível na busca por id. */
    public List<AgendamentoResponse> listarDoDia(Long barbeiroId, LocalDate data) {
        return agendaDoDia(barbeiroId, data).stream().map(AgendamentoResponse::de).toList();
    }

    public AgendaResponse mostrarAgenda(LocalDate de, LocalDate ate, Long barbeiroId) {
        exigirPeriodoValido(de, ate);
        List<Agendamento> agenda =
                repository.buscarAgenda(barbeiroId, de.atStartOfDay(), ate.plusDays(1).atStartOfDay());
        if (agenda.size() > MAXIMO_NA_AGENDA) {
            throw new RegraNegocioException("São agendamentos demais para mostrar de uma vez. Escolha menos dias.");
        }
        return AgendaResponse.de(agenda);
    }

    /** Quantos ainda vão começar, contando hoje como o primeiro dos 30 dias, e qual é o primeiro deles. */
    public ProximosResponse mostrarProximos(Long barbeiroId) {
        LocalDateTime agora = agora();
        return ProximosResponse.de(repository.buscarAgenda(barbeiroId, agora,
                agora.toLocalDate().plusDays(DIAS_DOS_PROXIMOS).atStartOfDay()));
    }

    /** Os últimos que entraram, para qualquer dia. Traz também os cancelados, que a Agenda não anuncia. */
    public List<ItemDaAgendaResponse> listarRecentes() {
        return repository.buscarUltimos(RECENTES).stream().map(ItemDaAgendaResponse::de).toList();
    }

    /**
     * Os que ainda vão começar num dia em que o barbeiro não atende mais, porque a data fechou ou porque ele deixou de
     * trabalhar nesse dia da semana. Continuam valendo até a barbearia combinar outro horário ou cancelar.
     */
    public List<ItemDaAgendaResponse> listarEmDiasFechados() {
        LocalDateTime agora = agora();
        Calendario calendario = dataFechadaService.calendario(agora.toLocalDate(), null);
        return repository.buscarAtivosDesde(agora).stream()
                .filter(marcado -> !calendario.atende(marcado.getBarbeiro(), marcado.getInicio().toLocalDate()))
                .limit(MAXIMO_NA_AGENDA)
                .map(ItemDaAgendaResponse::de)
                .toList();
    }

    public AgendamentoResponse buscar(Long id) {
        return AgendamentoResponse.de(encontrar(id));
    }

    @Transactional
    public AgendamentoResponse agendar(AgendamentoRequest dados) {
        Cliente cliente = clienteService.encontrar(dados.clienteId());
        List<Servico> servicos = encontrarServicos(dados.servicoId(), dados.adicionalIds());
        String codigo = Codigo.sortear();
        return AgendamentoResponse.de(marcar(cliente, null, dados.barbeiroId(), servicos, dados.inicio(), codigo), codigo);
    }

    /** Se o horário for recusado, o cadastro do cliente novo é desfeito junto. */
    @Transactional
    public AgendamentoConfirmadoResponse agendarPorTelefone(AgendamentoPorTelefoneRequest dados) {
        Cliente cliente = clienteService.encontrarOuCadastrar(dados.cliente());
        List<Servico> servicos = encontrarServicos(dados.servicoId(), dados.adicionalIds());
        String codigo = Codigo.sortear();
        return AgendamentoConfirmadoResponse.de(
                marcar(cliente, dados.cliente().nome().strip(), dados.barbeiroId(), servicos, dados.inicio(), codigo),
                codigo);
    }

    @Transactional
    public AgendamentoResponse cancelar(Long id) {
        Agendamento agendamento = encontrar(id);
        cancelar(agendamento);
        return AgendamentoResponse.de(agendamento);
    }

    public MeuHorarioResponse verPeloCodigo(MeuHorarioRequest dados) {
        return MeuHorarioResponse.de(encontrarPeloCodigo(dados), agora());
    }

    /** A barbearia pode cancelar qualquer um pela Agenda. O cliente, só o que ainda não começou. */
    @Transactional
    public MeuHorarioResponse cancelarPeloCodigo(MeuHorarioRequest dados) {
        Agendamento agendamento = encontrarPeloCodigo(dados);
        if (agendamento.comecouAntesDe(agora())) {
            throw new RegraNegocioException("Esse horário já passou e não pode mais ser cancelado.");
        }
        cancelar(agendamento);
        return MeuHorarioResponse.de(agendamento, agora());
    }

    public List<HorarioLivreResponse> listarHorariosLivres(Long barbeiroId, LocalDate data, Long servicoId,
            Set<Long> adicionalIds) {
        Barbeiro barbeiro = barbeiroService.encontrar(barbeiroId);
        List<Servico> servicos = encontrarServicos(servicoId, adicionalIds);
        exigirQueAtenda(barbeiro, servicos);
        if (!dataFechadaService.calendario(data, data).atende(barbeiro, data)) {
            return List.of();
        }
        return horariosLivres(barbeiro, data, Agendamento.somarMinutos(servicos), agendaDoDia(barbeiroId, data))
                .toList();
    }

    public List<LocalDate> listarDiasLivres(Long barbeiroId, LocalDate de, LocalDate ate, Long servicoId,
            Set<Long> adicionalIds) {
        exigirPeriodoValido(de, ate);
        Barbeiro barbeiro = barbeiroService.encontrar(barbeiroId);
        List<Servico> servicos = encontrarServicos(servicoId, adicionalIds);
        exigirQueAtenda(barbeiro, servicos);

        int minutos = Agendamento.somarMinutos(servicos);
        LocalDate depois = ate.plusDays(1);
        Calendario calendario = dataFechadaService.calendario(de, ate);
        Map<LocalDate, List<Agendamento>> agenda = repository
                .buscarAtivos(barbeiroId, de.atStartOfDay(), depois.atStartOfDay()).stream()
                .collect(Collectors.groupingBy(agendamento -> agendamento.getInicio().toLocalDate()));

        return de.datesUntil(depois)
                .filter(dia -> calendario.atende(barbeiro, dia))
                .filter(dia -> horariosLivres(barbeiro, dia, minutos, agenda.getOrDefault(dia, List.of()))
                        .findAny().isPresent())
                .toList();
    }

    /** Os dias em que o barbeiro não atende. Um dia que não está aqui nem nos livres está lotado. */
    public List<LocalDate> listarDiasFechados(Long barbeiroId, LocalDate de, LocalDate ate) {
        exigirPeriodoValido(de, ate);
        Barbeiro barbeiro = barbeiroService.encontrar(barbeiroId);
        Calendario calendario = dataFechadaService.calendario(de, ate);
        return de.datesUntil(ate.plusDays(1)).filter(dia -> !calendario.atende(barbeiro, dia)).toList();
    }

    private Stream<HorarioLivreResponse> horariosLivres(Barbeiro barbeiro, LocalDate dia, int minutos,
            List<Agendamento> agenda) {
        LocalDateTime agora = agora();
        LocalDateTime entrada = dia.atTime(barbeiro.getInicioExpediente());
        int passou = entrada.getMinute() % INTERVALO_MINUTOS;
        // Quem entra às 09:15 começa a atender às 09:30
        LocalDateTime primeiro = passou == 0 ? entrada : entrada.plusMinutes(INTERVALO_MINUTOS - passou);
        return Stream.iterate(primeiro, inicio -> inicio.plusMinutes(INTERVALO_MINUTOS))
                .map(inicio -> new HorarioLivreResponse(inicio, inicio.plusMinutes(minutos)))
                .takeWhile(horario -> cabeNoExpediente(barbeiro, dia, horario.inicio(), horario.fim()))
                .filter(horario -> !horario.inicio().isBefore(agora))
                .filter(horario -> estaLivre(agenda, horario.inicio(), horario.fim()));
    }

    private Agendamento marcar(Cliente cliente, String nomeDigitado, Long barbeiroId, List<Servico> servicos,
            LocalDateTime inicio, String codigo) {
        Barbeiro barbeiro = barbeiroService.encontrarParaAgendar(barbeiroId);
        exigirQueAtenda(barbeiro, servicos);

        Agendamento novo = new Agendamento(cliente, nomeDigitado, barbeiro, servicos, inicio, codigo);
        LocalDate dia = inicio.toLocalDate();

        if (novo.comecouAntesDe(agora())) {
            throw new RegraNegocioException("Esse horário já passou.");
        }
        if (inicio.getMinute() % INTERVALO_MINUTOS != 0) {
            throw new RegraNegocioException(
                    "Os horários começam na hora cheia ou na meia hora, como 09:00 e 09:30. Escolha outro.");
        }
        if (!dataFechadaService.calendario(dia, dia).atende(barbeiro, dia)) {
            throw new RegraNegocioException(
                    "Esse dia está fechado para %s. Escolha outra data.".formatted(barbeiro.getNome()));
        }
        if (!cabeNoExpediente(barbeiro, dia, inicio, novo.getFim())) {
            throw new RegraNegocioException("O atendimento precisa caber no expediente do barbeiro, das %s às %s."
                    .formatted(barbeiro.getInicioExpediente(), barbeiro.getFimExpediente()));
        }
        if (!estaLivre(agendaDoDia(barbeiroId, dia), inicio, novo.getFim())) {
            throw new ConflitoException("O barbeiro já tem um agendamento nesse horário.");
        }
        // Se outro pedido ocupar o horário neste instante, quem recusa é a restrição do banco
        Agendamento salvo = repository.save(novo);
        avisar(TipoAviso.AGENDADO, salvo);
        return salvo;
    }

    private void cancelar(Agendamento agendamento) {
        agendamento.cancelar();
        avisar(TipoAviso.CANCELADO, agendamento);
    }

    /** O aviso só sai depois que a transação termina. Se ela for desfeita, ninguém é avisado. */
    private void avisar(TipoAviso tipo, Agendamento agendamento) {
        eventos.publishEvent(new Aviso(tipo, agendamento.getNomeParaContato(), agendamento.getCliente().getTelefone(),
                agendamento.getServico().getNome(), agendamento.getAdicionais().stream().map(Servico::getNome).toList(),
                agendamento.getBarbeiro().getNome(), agendamento.getInicio()));
    }

    private LocalDateTime agora() {
        return LocalDateTime.now(relogio);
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

    private void exigirPeriodoValido(LocalDate de, LocalDate ate) {
        if (ate.isBefore(de)) {
            throw new RegraNegocioException("O último dia não pode ser antes do primeiro.");
        }
        if (ate.isAfter(de.plusDays(MAXIMO_DE_DIAS - 1))) {
            throw new RegraNegocioException("Escolha no máximo %d dias.".formatted(MAXIMO_DE_DIAS));
        }
    }

    private void exigirQueAtenda(Barbeiro barbeiro, List<Servico> servicos) {
        if (!barbeiro.isAtivo()) {
            throw new RegraNegocioException("Esse barbeiro está desativado.");
        }
        for (Servico servico : servicos) {
            if (!servico.isAtivo()) {
                throw new RegraNegocioException("O serviço %s está desativado.".formatted(servico.getNome()));
            }
            if (!barbeiro.faz(servico)) {
                throw new RegraNegocioException("%s não faz %s.".formatted(barbeiro.getNome(), servico.getNome()));
            }
        }
        recusarCorteEBarbaSeparados(barbeiro, servicos);
    }

    /** Se o barbeiro faz o combo e ele sai mais barato, vale o combo. O site faz a mesma conta (regras.js). */
    private void recusarCorteEBarbaSeparados(Barbeiro barbeiro, List<Servico> servicos) {
        List<Servico> cortes = doTipo(Desenho.CORTE, servicos);
        List<Servico> barbas = doTipo(Desenho.BARBA, servicos);
        if (cortes.isEmpty() || barbas.isEmpty()) {
            return;
        }
        List<Servico> combos = servicoService.encontrarCombos();
        for (Servico corte : cortes) {
            for (Servico barba : barbas) {
                barbeiro.comboPorMenosDe(corte.getPreco().add(barba.getPreco()), combos).ifPresent(combo -> {
                    throw new RegraNegocioException("%s e %s juntos têm combo, que sai mais barato. Escolha %s."
                            .formatted(corte.getNome(), barba.getNome(), combo.getNome()));
                });
            }
        }
    }

    private List<Servico> doTipo(Desenho desenho, List<Servico> servicos) {
        return servicos.stream().filter(servico -> servico.getDesenho() == desenho).toList();
    }

    /** O principal vem primeiro. Um agendamento antigo não passa por aqui, então continua abrindo. */
    private List<Servico> encontrarServicos(Long servicoId, Set<Long> adicionalIds) {
        if (adicionalIds.contains(servicoId)) {
            throw new RegraNegocioException("O serviço principal não pode se repetir nos adicionais.");
        }
        List<Servico> servicos =
                Stream.concat(Stream.of(servicoId), adicionalIds.stream()).map(servicoService::encontrar).toList();
        for (Servico completo : servicos) {
            for (Servico outro : servicos) {
                if (completo.getDesenho().jaInclui(outro.getDesenho())) {
                    throw new RegraNegocioException("%s já inclui %s. Escolha só um dos dois."
                            .formatted(completo.getNome(), outro.getNome()));
                }
            }
        }
        List<Servico> deCabelo = servicos.stream().filter(servico -> servico.getDesenho().ehDeCabelo()).toList();
        if (deCabelo.size() > 1) {
            throw new RegraNegocioException(
                    "%s e %s não podem ir no mesmo agendamento. Escolha só um serviço de cabelo."
                            .formatted(deCabelo.get(0).getNome(), deCabelo.get(1).getNome()));
        }
        return servicos;
    }

    /** A mensagem é a mesma para qualquer erro: não revela se o código existe nem se o telefone tem horário. */
    private Agendamento encontrarPeloCodigo(MeuHorarioRequest dados) {
        return repository.buscarPeloCodigo(Codigo.resumir(dados.codigo()), Telefone.soDigitos(dados.telefone()))
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Nenhum horário com esse código e esse telefone. Confira os dois e tente de novo."));
    }

    private Agendamento encontrar(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Agendamento %d não encontrado.".formatted(id)));
    }
}
