package br.com.barbearia.comum;

import static br.com.barbearia.comum.LimiteDeTentativas.JANELA;
import static br.com.barbearia.comum.LimiteDeTentativas.MAXIMO_DE_ERROS;
import static br.com.barbearia.comum.LimiteDeTentativas.MAXIMO_DE_REDES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LimiteDeTentativasTest {

    private static final Instant COMECO = Instant.parse("2027-01-14T13:05:00Z");
    private static final String CASA = "203.0.113.1";
    private static final String OUTRA_CASA = "203.0.113.2";

    private final Clock relogio = mock(Clock.class);
    private final LimiteDeTentativas limite = new LimiteDeTentativas(relogio, RecursoNaoEncontradoException.class);

    @BeforeEach
    void comecar() {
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
    void acertarNaoGastaTentativaNemPerdoaOsErros() {
        errar(CASA, MAXIMO_DE_ERROS - 1);
        for (int i = 0; i < 50; i++) {
            acertar(CASA);
        }
        errar(CASA, 1);

        assertThatThrownBy(() -> acertar(CASA)).isInstanceOf(MuitasTentativasException.class);
    }

    /** Quem tentou cancelar duas vezes acertou o código e o telefone. */
    @Test
    void outrosErrosNaoContam() {
        for (int i = 0; i < 50; i++) {
            assertThatThrownBy(() -> limite.limitar(CASA, () -> {
                throw new ConflitoException("O agendamento já está cancelado.");
            })).isInstanceOf(ConflitoException.class);
        }
    }

    /** Cada busca começa antes de a anterior terminar, como numa rajada. */
    @Test
    void umaRajadaNaoPassaDoLimite() {
        assertThat(buscarEnquantoOutrasNaoTerminam(MAXIMO_DE_ERROS)).isEqualTo(MAXIMO_DE_ERROS);

        assertThatThrownBy(() -> buscarEnquantoOutrasNaoTerminam(MAXIMO_DE_ERROS + 1))
                .isInstanceOf(MuitasTentativasException.class);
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
    void aMemoriaNaoCresceSemFim() {
        errar(CASA, MAXIMO_DE_ERROS);
        for (int i = 0; i < MAXIMO_DE_REDES; i++) {
            errar("endereco-" + i, 1);
        }

        assertThatCode(() -> acertar(CASA)).as("o mais antigo saiu para dar lugar").doesNotThrowAnyException();
    }

    private void passar(Duration tempo) {
        when(relogio.instant()).thenReturn(COMECO.plus(tempo));
    }

    private void acertar(String endereco) {
        assertThat(limite.<String>limitar(endereco, () -> "achado")).isEqualTo("achado");
    }

    private void errar(String endereco, int vezes) {
        for (int i = 0; i < vezes; i++) {
            assertThatThrownBy(() -> limite.limitar(endereco, () -> {
                throw new RecursoNaoEncontradoException("Nenhum horário.");
            })).isInstanceOf(RecursoNaoEncontradoException.class);
        }
    }

    private int buscarEnquantoOutrasNaoTerminam(int quantas) {
        return quantas == 0 ? 0 : 1 + limite.limitar(CASA, () -> buscarEnquantoOutrasNaoTerminam(quantas - 1));
    }
}
