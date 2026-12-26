package br.com.barbearia.aviso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

import br.com.barbearia.aviso.ServidorFalso.Pedido;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** Os telefones, chaves e tokens daqui são inventados. */
@ExtendWith(OutputCaptureExtension.class)
class AvisoTest {

    private static final String TELEFONE = "+5521999991234";
    private static final String CHAVE = "chave&inventada=1";
    private static final String TOKEN = "123456:token-inventado";
    private static final Aviso AVISO =
            new Aviso(TipoAviso.AGENDADO, "Corte & barba", "João", LocalDateTime.parse("2027-01-15T14:00"));
    private static final String TEXTO = """
            Novo agendamento
            Serviço: Corte & barba
            Barbeiro: João
            Data: 15/01/2027 às 14:00""";

    private final ServidorFalso servidor = new ServidorFalso();

    @AfterEach
    void fechar() {
        servidor.close();
    }

    @Test
    void oTextoTemSoTipoServicoBarbeiroDataEHora() {
        assertThat(AVISO.texto()).isEqualTo(TEXTO);
        assertThat(new Aviso(TipoAviso.CANCELADO, "Corte", "Ana", LocalDateTime.parse("2027-02-01T09:05")).texto())
                .isEqualTo("Agendamento cancelado\nServiço: Corte\nBarbeiro: Ana\nData: 01/02/2027 às 09:05");
    }

    @Test
    void enviaPeloCallMeBotNoFormatoDaDocumentacao() throws Exception {
        servidor.responder(200, "Message queued.");

        whatsapp(TELEFONE).avisar(AVISO);

        assertThat(servidor.pedidos).containsExactly(new Pedido("GET", "/whatsapp.php",
                Map.of("phone", TELEFONE, "text", TEXTO, "apikey", CHAVE)));
    }

    @Test
    void enviaPeloTelegram() throws Exception {
        servidor.responder(200, "{\"ok\": true}");

        telegram().avisar(AVISO);

        assertThat(servidor.pedidos).containsExactly(new Pedido("POST", "/bot" + TOKEN + "/sendMessage",
                Map.of("chat_id", "987", "text", TEXTO)));
    }

    /** O CallMeBot recusa com 2xx e o motivo no texto. */
    @ParameterizedTest
    @CsvSource({
            "201, ERROR: phone parameter is <b>missing</b>",
            "203, APIKey is invalid for +5521999991234",
            "500, falhou"})
    void percebeARecusaDoCallMeBotSemRepetirAResposta(int status, String resposta) {
        servidor.responder(status, resposta);

        assertThatThrownBy(() -> whatsapp(TELEFONE).avisar(AVISO))
                .isInstanceOf(AvisoNaoEnviadoException.class)
                .hasMessage("o CallMeBot recusou (HTTP %d). Confira o telefone e a chave".formatted(status));
    }

    @Test
    void percebeARecusaDoTelegram() {
        servidor.responder(401, "{\"ok\": false}");

        assertThatThrownBy(() -> telegram().avisar(AVISO))
                .hasMessage("o Telegram recusou (HTTP 401). Confira o token e o chat");
    }

    @Test
    void desisteQuandoPassaDoTempoLimite() {
        CountDownLatch fim = new CountDownLatch(1);
        servidor.antesDeResponder(() -> esperar(fim));

        assertThatThrownBy(() -> whatsapp(TELEFONE).avisar(AVISO)).hasMessage("não respondeu em 300 ms");
        fim.countDown();
    }

    @Test
    void oErroDeConexaoNaoMostraOEndereco() {
        servidor.close();

        assertThatThrownBy(() -> whatsapp(TELEFONE).avisar(AVISO))
                .hasMessage("falha na conexão (ConnectException)").hasNoCause();
    }

    @ParameterizedTest
    @ValueSource(strings = {"+55 (21) 99999-1234", " +5521999991234 "})
    void aceitaOTelefoneComEspacosEParenteses(String telefone) throws Exception {
        whatsapp(telefone).avisar(AVISO);

        assertThat(servidor.pedidos.element().campos()).containsEntry("phone", TELEFONE);
    }

    @Test
    void semConfiguracaoOPadraoENenhum() {
        new ApplicationContextRunner().withUserConfiguration(AvisoConfig.class).run(contexto ->
                assertThat(contexto.getBean(Avisador.class).criarCanal()).isInstanceOf(CanalNenhum.class));
    }

    @Test
    void cadaCanalTemOSeuAvisador() {
        assertThat(whatsapp(TELEFONE).criarCanal()).isInstanceOf(CanalWhatsApp.class);
        assertThat(telegram().criarCanal()).isInstanceOf(CanalTelegram.class);
        assertThat(avisador(" WhatsApp ", TELEFONE, CHAVE, "", "").criarCanal()).isInstanceOf(CanalWhatsApp.class);
    }

    @Test
    void configuracaoIncompletaDesligaODizendoSoONomeDaVariavel(CapturedOutput saida) {
        List<Avisador> avisadores = List.of(
                avisador("whatsapp", "", CHAVE, "", ""),
                avisador("whatsapp", "21999991234", CHAVE, "", ""),
                avisador("whatsapp", TELEFONE, " ", "", ""),
                avisador("telegram", "", "", "", "987"),
                avisador("telegram", "", "", "token errado", "987"),
                avisador("telegram", "", "", TOKEN, ""),
                avisador(CHAVE, "", "", "", ""));

        assertThat(avisadores).allSatisfy(avisador ->
                assertThat(avisador.criarCanal()).isInstanceOf(CanalNenhum.class));
        assertThat(saida).contains("AVISO_WHATSAPP_TELEFONE", "AVISO_WHATSAPP_CHAVE", "AVISO_TELEGRAM_TOKEN",
                "AVISO_TELEGRAM_CHAT", "AVISO_CANAL").doesNotContain("99999", "inventad", "token errado");
    }

    @Test
    void osDadosNaoAparecemAoVirarTexto() {
        AvisoProperties dados = dados("whatsapp", TELEFONE, CHAVE, TOKEN, "987");

        assertThat(dados.toString() + dados.whatsapp() + dados.telegram()).doesNotContain("99999", "inventad", "987");
    }

    private Avisador whatsapp(String telefone) {
        return avisador("whatsapp", telefone, CHAVE, "", "");
    }

    private Avisador telegram() {
        return avisador("telegram", "", "", TOKEN, "987");
    }

    private Avisador avisador(String canal, String telefone, String chave, String token, String chatId) {
        return new AvisoConfig().avisador(dados(canal, telefone, chave, token, chatId));
    }

    private AvisoProperties dados(String canal, String telefone, String chave, String token, String chatId) {
        return new AvisoProperties(canal, Duration.ofMillis(300),
                new AvisoProperties.WhatsApp(servidor.endereco() + "/whatsapp.php", telefone, chave),
                new AvisoProperties.Telegram(servidor.endereco(), token, chatId));
    }

    private static void esperar(CountDownLatch fim) {
        try {
            fim.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
