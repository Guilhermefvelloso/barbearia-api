package br.com.barbearia.acesso;

import java.util.function.Supplier;

import br.com.barbearia.comum.LimiteDeTentativas;
import br.com.barbearia.comum.MuitasTentativasException;
import br.com.barbearia.comum.Tentativa;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.stereotype.Component;
import org.springframework.util.function.SingletonSupplier;

/** Confere o único usuário da área da barbearia. Sem usuário e senha na configuração, ninguém entra. */
@Component
class LoginDoAdministrador implements AuthenticationProvider {

    private static final Logger LOG = LoggerFactory.getLogger(LoginDoAdministrador.class);

    private final Administrador administrador;
    private final LimiteDeTentativas limite;
    private final Supplier<DaoAuthenticationProvider> conferencia = SingletonSupplier.of(this::prepararConferencia);

    LoginDoAdministrador(Administrador administrador, LimiteDeTentativas limite) {
        this.administrador = administrador;
        this.limite = limite;
        if (!administrador.oQueFalta().isEmpty()) {
            LOG.warn("A área da barbearia está bloqueada. Falta definir {}.", administrador.oQueFalta());
        }
    }

    private DaoAuthenticationProvider prepararConferencia() {
        var preparada = new DaoAuthenticationProvider(new InMemoryUserDetailsManager(
                User.withUsername(administrador.nome()).password(administrador.resumoDaSenha()).roles("ADMIN").build()));
        preparada.setPasswordEncoder(administrador.resumidor());
        return preparada;
    }

    @Override
    public Authentication authenticate(Authentication tentativa) {
        if (!administrador.oQueFalta().isEmpty()) {
            throw new DisabledException("Falta definir " + administrador.oQueFalta());
        }
        String endereco = ((WebAuthenticationDetails) tentativa.getDetails()).getRemoteAddress();
        try {
            return limite.limitar(Tentativa.LOGIN, endereco, () -> conferencia.get().authenticate(tentativa));
        } catch (MuitasTentativasException ex) {
            // O Spring Security só trata exceções de autenticação. A original vai junto, com o tempo de espera.
            throw new LockedException(ex.getMessage(), ex);
        }
    }

    @Override
    public boolean supports(Class<?> tipo) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(tipo);
    }
}
