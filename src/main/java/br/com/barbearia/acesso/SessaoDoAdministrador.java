package br.com.barbearia.acesso;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpRequestResponseHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.stereotype.Component;

/**
 * Lembra quem entrou. A sessão fica no banco e continua valendo quando a API reinicia, então guarda só dois textos,
 * que uma atualização das bibliotecas não estraga. Trocar o usuário ou a senha na configuração encerra todas.
 */
@Component
class SessaoDoAdministrador implements SecurityContextRepository {

    private static final String USUARIO = "usuario";
    private static final String RESUMO_DA_SENHA = "resumoDaSenha";

    private final Administrador administrador;
    private final JdbcIndexedSessionRepository sessoes;

    SessaoDoAdministrador(Administrador administrador, JdbcIndexedSessionRepository sessoes) {
        this.administrador = administrador;
        this.sessoes = sessoes;
    }

    /** O Spring Security também chama ao sair, com o contexto vazio. Nessa hora, a sessão já foi apagada. */
    @Override
    public void saveContext(SecurityContext contexto, HttpServletRequest pedido, HttpServletResponse resposta) {
        if (contexto.getAuthentication() == null) {
            return;
        }
        // Só o login cria sessões, então basta limpar as vencidas aqui. Uma tarefa com hora marcada não rodaria
        // com a API desligada.
        sessoes.cleanUpExpiredSessions();
        HttpSession sessao = pedido.getSession();
        sessao.setAttribute(USUARIO, administrador.nome());
        sessao.setAttribute(RESUMO_DA_SENHA, administrador.resumoDaSenha());
    }

    /** O Spring Security só chama quando precisa saber quem entrou. As páginas do cliente não esperam pelo banco. */
    @Override
    @SuppressWarnings("deprecation")
    public SecurityContext loadContext(HttpRequestResponseHolder troca) {
        HttpSession sessao = troca.getRequest().getSession(false);
        if (sessao == null) {
            return null;
        }
        if (!administrador.continuaCom((String) sessao.getAttribute(USUARIO),
                (String) sessao.getAttribute(RESUMO_DA_SENHA))) {
            sessao.invalidate();
            return null;
        }
        return new SecurityContextImpl(UsernamePasswordAuthenticationToken.authenticated(
                administrador.nome(), null, AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
    }

    @Override
    public boolean containsContext(HttpServletRequest pedido) {
        return pedido.getSession(false) != null;
    }
}
