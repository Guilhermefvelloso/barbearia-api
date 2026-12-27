package br.com.barbearia.acesso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.function.Supplier;

import br.com.barbearia.comum.LimiteDeTentativas;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

@ExtendWith(OutputCaptureExtension.class)
class LoginDoAdministradorTest {

    @ParameterizedTest
    @CsvSource({
            "'',      '',               Falta definir ADMIN_USUARIO e ADMIN_SENHA.",
            "' ',     senha-inventada,  Falta definir ADMIN_USUARIO.",
            "fulano,  ' ',              Falta definir ADMIN_SENHA."})
    void semAsVariaveisNinguemEntraEOLogDizQualFalta(String usuario, String senha, String falta,
            CapturedOutput saida) {
        LoginDoAdministrador login = login(new AdministradorProperties(usuario, senha));

        assertThat(saida.getAll()).contains("A área da barbearia está bloqueada. " + falta)
                .doesNotContain("fulano", "senha-inventada");
        assertThatThrownBy(() -> entrar(login, usuario, senha)).isInstanceOf(DisabledException.class);
    }

    @Test
    void comAsDuasNaoAvisaNadaENaoMostraOsValores(CapturedOutput saida) {
        AdministradorProperties dados = new AdministradorProperties(" fulano ", "senha-inventada");

        assertThat(entrar(login(dados), "fulano", "senha-inventada").isAuthenticated()).isTrue();
        assertThat(saida.getAll()).isEmpty();
        assertThat(dados.toString()).doesNotContain("fulano", "senha-inventada");
    }

    /** O Spring troca ${...} pelo valor de outra configuração. Numa senha, o texto precisa ficar como foi escrito. */
    @ParameterizedTest
    @CsvSource({"a${b}c", "a${b", "a#{b}c", "a\\b\"c'd%PATH%", "' com espaços nas pontas '"})
    void aceitaSimbolosNaSenha(String senha) {
        StandardEnvironment ambiente = new StandardEnvironment();
        ambiente.getPropertySources().addFirst(new MapPropertySource("teste", Map.of(
                "barbearia.admin.usuario", "fulano", "barbearia.admin.senha", "${ADMIN_SENHA:}", "ADMIN_SENHA", senha)));
        AdministradorProperties dados = Binder.get(ambiente)
                .bind("barbearia.admin", AdministradorProperties.class).get();

        assertThat(dados.senha()).isEqualTo(senha);
    }

    /** O limite é testado em LimiteDeTentativasTest. Aqui, deixa passar tudo. */
    private static LoginDoAdministrador login(AdministradorProperties dados) {
        LimiteDeTentativas limite = mock(LimiteDeTentativas.class);
        when(limite.limitar(any(), any(), any())).thenAnswer(chamada -> chamada.<Supplier<?>>getArgument(2).get());
        return new LoginDoAdministrador(new Administrador(dados), limite);
    }

    private static Authentication entrar(LoginDoAdministrador login, String usuario, String senha) {
        var tentativa = new UsernamePasswordAuthenticationToken(usuario, senha);
        tentativa.setDetails(new WebAuthenticationDetails(new MockHttpServletRequest()));
        return login.authenticate(tentativa);
    }
}
