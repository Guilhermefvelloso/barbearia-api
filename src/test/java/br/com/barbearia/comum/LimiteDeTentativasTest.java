package br.com.barbearia.comum;

import static br.com.barbearia.comum.LimiteDeTentativas.JANELA;
import static br.com.barbearia.comum.LimiteDeTentativas.MAXIMO_DE_ERROS;
import static br.com.barbearia.comum.Tentativa.LOGIN;
import static br.com.barbearia.comum.Tentativa.MEU_HORARIO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** A contagem fica no banco, então os testes usam um de verdade. São ignorados se o Docker estiver fechado. */
@Testcontainers(disabledWithoutDocker = true)
class LimiteDeTentativasTest {

    private static final Instant COMECO = Instant.parse("2027-01-14T13:05:00Z");
    private static final String CASA = "203.0.113.1";
    private static final String OUTRA_CASA = "203.0.113.2";

    @Container
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17");

    private static JdbcClient banco;

    private final Clock relogio = mock(Clock.class);
    private final LimiteDeTentativas limite = new LimiteDeTentativas(banco, relogio);
    /** O mesmo limite, em outra instância da API. */
    private final LimiteDeTentativas emOutraInstancia = new LimiteDeTentativas(banco, relogio);

    @BeforeAll
    static void criarTabelas() {
        var origem = new DriverManagerDataSource(BANCO.getJdbcUrl(), BANCO.getUsername(), BANCO.getPassword());
        Flyway.configure().dataSource(origem).load().migrate();
        banco = JdbcClient.create(origem);
    }

    @BeforeEach
    void comecar() {
        banco.sql("TRUNCATE tentativas").update();
        when(relogio.getZone()).thenReturn(ZoneOffset.UTC);
        passar(Duration.ZERO);
    }

    @Test
    void bloqueiaSoQuemErrouDemaisELiberaDepoisDaJanela() {
        errar(CASA, 1);
        passar(Duration.ofMinutes(5));
        errar(CASA, MAXIMO_DE_ERROS - 1);

        assertThatThrownBy(() -> acertar(CASA)).isInstanceOf(MuitasTentativasException.class)
                .hasMessage("Muitas tentativas. Espere 10 minutos e tente de novo.");
        assertThatCode(() -> acertar(OUTRA_CASA)).doesNotThrowAnyException();

        passar(JANELA.minusSeconds(1));
        assertThatThrownBy(() -> acertar(CASA)).isInstanceOf(MuitasTentativasException.class)
                .hasMessage("Muitas tentativas. Espere 1 minuto e tente de novo.");

        passar(JANELA);
        assertThatCode(() -> acertar(CASA)).doesNotThrowAnyException();
    }

    @Test
    void contaJuntoEmTodasAsInstanciasMasCadaTipoSeparado() {
        errar(CASA, MAXIMO_DE_ERROS);

        assertThatThrownBy(() -> emOutraInstancia.limitar(MEU_HORARIO, CASA, () -> "achado"))
                .isInstanceOf(MuitasTentativasException.class);
        assertThat(emOutraInstancia.<String>limitar(LOGIN, CASA, () -> "entrou")).isEqualTo("entrou");
    }

    @Test
    void acertarNaoGastaTentativaNemPerdoaOsErros() {
        errar(CASA, MAXIMO_DE_ERROS - 1);
        for (int i = 0; i < 20; i++) {
            acertar(CASA);
        }
        errar(CASA, 1);

        assertThatThrownBy(() -> acertar(CASA)).isInstanceOf(MuitasTentativasException.class);
    }

    /** Quem tentou cancelar duas vezes acertou o código e o telefone. */
    @Test
    void outrosErrosNaoContam() {
        for (int i = 0; i < 20; i++) {
            assertThatThrownBy(() -> limite.limitar(MEU_HORARIO, CASA, () -> {
                throw new ConflitoException("O agendamento já está cancelado.");
            })).isInstanceOf(ConflitoException.class);
        }
    }

    /** Cada busca começa antes de a anterior terminar, como numa rajada. */
    @Test
    void umaRajadaNaoPassaDoLimite() {
        assertThat(buscarEnquantoOutrasNaoTerminam(MAXIMO_DE_ERROS)).isEqualTo(MAXIMO_DE_ERROS);
        assertThat(guardadas()).isEmpty();

        assertThatThrownBy(() -> buscarEnquantoOutrasNaoTerminam(MAXIMO_DE_ERROS + 1))
                .isInstanceOf(MuitasTentativasException.class);
    }

    /** Duas instâncias, com dezenas de pedidos ao mesmo tempo. A contagem precisa fechar exatamente. */
    @Test
    void contaCertoComMuitosPedidosAoMesmoTempo() throws Exception {
        assertThat(quantosPassam(40, () -> {
            throw new RecursoNaoEncontradoException("Nenhum horário.");
        })).isEqualTo(MAXIMO_DE_ERROS);
        assertThat(guardadas()).containsExactly(CASA + ": " + MAXIMO_DE_ERROS);

        passar(JANELA);
        assertThat(quantosPassam(40, () -> { })).isPositive();
        assertThat(guardadas()).as("quem não errou não fica no banco").isEmpty();
    }

    @Test
    void noIpv6ContaARedeInteira() {
        for (int i = 0; i < MAXIMO_DE_ERROS; i++) {
            errar("2001:db8:1:2:0:0:0:" + i, 1);
        }

        assertThatThrownBy(() -> acertar("2001:db8:1:2::ffff")).isInstanceOf(MuitasTentativasException.class);
        assertThatCode(() -> acertar("2001:db8:1:3::1")).doesNotThrowAnyException();
        assertThatCode(() -> acertar("::isto:não:é:um:endereço")).doesNotThrowAnyException();
    }

    @Test
    void asContagensVencidasSaemDoBanco() {
        errar(CASA, 3);
        passar(Duration.ofMinutes(10));
        errar(OUTRA_CASA, 1);
        assertThat(guardadas()).containsExactly(CASA + ": 3", OUTRA_CASA + ": 1");

        passar(JANELA);
        errar("203.0.113.3", 2);

        assertThat(guardadas()).containsExactly(OUTRA_CASA + ": 1", "203.0.113.3: 2");
    }

    private void passar(Duration tempo) {
        when(relogio.instant()).thenReturn(COMECO.plus(tempo));
    }

    private void acertar(String endereco) {
        assertThat(limite.<String>limitar(MEU_HORARIO, endereco, () -> "achado")).isEqualTo("achado");
    }

    private void errar(String endereco, int vezes) {
        for (int i = 0; i < vezes; i++) {
            assertThatThrownBy(() -> limite.limitar(MEU_HORARIO, endereco, () -> {
                throw new RecursoNaoEncontradoException("Nenhum horário.");
            })).isInstanceOf(RecursoNaoEncontradoException.class);
        }
    }

    private int buscarEnquantoOutrasNaoTerminam(int quantas) {
        return quantas == 0 ? 0
                : 1 + limite.limitar(MEU_HORARIO, CASA, () -> buscarEnquantoOutrasNaoTerminam(quantas - 1));
    }

    /** Solta todos os pedidos de uma vez, metade em cada instância, e diz quantos chegaram a ser conferidos. */
    private int quantosPassam(int pedidos, Runnable conferencia) throws InterruptedException {
        AtomicInteger conferidos = new AtomicInteger();
        CountDownLatch largada = new CountDownLatch(1);
        try (ExecutorService visitantes = Executors.newFixedThreadPool(pedidos)) {
            for (int i = 0; i < pedidos; i++) {
                LimiteDeTentativas instancia = i % 2 == 0 ? limite : emOutraInstancia;
                visitantes.execute(() -> {
                    try {
                        largada.await(10, TimeUnit.SECONDS);
                        instancia.limitar(MEU_HORARIO, CASA, () -> {
                            conferidos.incrementAndGet();
                            conferencia.run();
                            return null;
                        });
                    } catch (RecursoNaoEncontradoException | MuitasTentativasException ex) {
                        // É o esperado. Qualquer outro erro deixaria a contagem errada.
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
            largada.countDown();
        }
        return conferidos.get();
    }

    private static List<String> guardadas() {
        return banco.sql("SELECT rede || ': ' || erros FROM tentativas ORDER BY rede").query(String.class).list();
    }
}
