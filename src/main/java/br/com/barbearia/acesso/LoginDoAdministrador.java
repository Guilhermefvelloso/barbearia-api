package br.com.barbearia.acesso;

import java.time.Clock;

import br.com.barbearia.comum.LimiteDeTentativas;
import br.com.barbearia.comum.MuitasTentativasException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.stereotype.Component;

/** Confere o único usuário da área da barbearia. Sem usuário e senha na configuração, ninguém entra. */
@Component
class LoginDoAdministrador implements AuthenticationProvider {

    private static final Logger LOG = LoggerFactory.getLogger(LoginDoAdministrador.class);

    private final LimiteDeTentativas limite;
    private final String falta;
    private final DaoAuthenticationProvider conferencia;

    LoginDoAdministrador(AdministradorProperties dados, Clock relogio) {
        limite = new LimiteDeTentativas(relogio, BadCredentialsException.class);
        falta = dados.oQueFalta();
        if (falta.isEmpty()) {
            conferencia = conferirCom(dados);
        } else {
            conferencia = null;
            LOG.warn("A área da barbearia está bloqueada. Falta definir {}.", falta);
        }
    }

    /** O BCrypt, mais comum, recusa senhas com mais de 72 bytes. O PBKDF2 aceita uma frase longa. */
    private static DaoAuthenticationProvider conferirCom(AdministradorProperties dados) {
        PasswordEncoder resumo = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
        var usuarios = new InMemoryUserDetailsManager(User.withUsername(dados.usuario())
                .password(resumo.encode(dados.senha())).roles("ADMIN").build());
        var conferencia = new DaoAuthenticationProvider(usuarios);
        conferencia.setPasswordEncoder(resumo);
        return conferencia;
    }

    @Override
    public Authentication authenticate(Authentication tentativa) {
        if (!falta.isEmpty()) {
            throw new DisabledException("Falta definir " + falta);
        }
        String endereco = ((WebAuthenticationDetails) tentativa.getDetails()).getRemoteAddress();
        try {
            return limite.limitar(endereco, () -> conferencia.authenticate(tentativa));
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
