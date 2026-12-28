package br.com.barbearia.acesso;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.HEAD;
import static org.springframework.http.HttpMethod.POST;

import java.util.List;
import java.util.stream.Stream;

import br.com.barbearia.comum.Navegacao;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.session.autoconfigure.DefaultCookieSerializerCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.firewall.HttpStatusRequestRejectedHandler;
import org.springframework.security.web.firewall.RequestRejectedHandler;
import org.springframework.security.web.header.writers.CacheControlHeadersWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.util.UriComponentsBuilder;

/** Tudo exige login, menos o que está nas listas daqui. Um endpoint novo nasce protegido. */
@Configuration
@EnableConfigurationProperties(AdministradorProperties.class)
class SegurancaConfig {

    private static final String PAGINA_DE_LOGIN = "/entrar.html";

    /** As páginas do cliente e os arquivos do site. Nenhum deles tem dados. */
    private static final RequestMatcher SITE = rotas(GET, "/", "/index.html", "/agendar.html", "/meu-horario.html",
            PAGINA_DE_LOGIN, "/css/**", "/js/**", "/img/**", "/fontes/**", "/videos/**");

    /** Só o que essas páginas usam. Antes de pôr um endpoint aqui, confira se ele não mostra dados de clientes. */
    private static final RequestMatcher API_DO_SITE = new OrRequestMatcher(
            rotas(GET, "/barbearia", "/sessao", "/barbeiros/{id}/horarios-livres", "/barbeiros/{id}/dias-livres",
                    "/barbeiros/{id}/dias-fechados"),
            rotas(POST, "/agendamentos/por-telefone", "/meu-horario", "/meu-horario/cancelar"),
            // Com ?ativo=, estas listas também mostram os desativados, que são só da barbearia
            new AndRequestMatcher(rotas(GET, "/servicos", "/barbeiros"),
                    pedido -> !pedido.getParameterMap().containsKey("ativo")));

    @Bean
    SecurityFilterChain seguranca(HttpSecurity http, SessaoDoAdministrador sessao, Enderecos enderecos,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver erros) throws Exception {
        return http
                .securityContext(quem -> quem.securityContextRepository(sessao))
                .authorizeHttpRequests(rotas -> rotas
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(SITE, API_DO_SITE).permitAll()
                        .anyRequest().authenticated())
                // O token vai num cookie que o JavaScript do site lê e devolve no cabeçalho X-XSRF-TOKEN
                .csrf(csrf -> csrf.spa())
                .formLogin(login -> login
                        .loginPage(PAGINA_DE_LOGIN)
                        .loginProcessingUrl("/entrar")
                        .usernameParameter("usuario")
                        .passwordParameter("senha")
                        .successHandler((pedido, resposta, quem) -> resposta.setStatus(HttpStatus.NO_CONTENT.value()))
                        .failureHandler((pedido, resposta, erro) -> erros.resolveException(pedido, resposta, null, erro)))
                .logout(saida -> saida
                        .logoutUrl("/sair")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .exceptionHandling(recusa -> recusa
                        .authenticationEntryPoint(pedirLogin(enderecos, erros))
                        .accessDeniedHandler((pedido, resposta, erro) ->
                                erros.resolveException(pedido, resposta, null, erro)))
                // A página pedida vai no endereço do login. Guardada aqui, ela criaria uma sessão para cada visitante.
                .requestCache(pedidos -> pedidos.requestCache(new NullRequestCache()))
                .headers(cabecalhos -> cabecalhos
                        // Quem entrou por HTTPS só volta por HTTPS. Os subdomínios podem ser outros sites, então ficam de fora.
                        .httpStrictTransportSecurity(https -> https.includeSubDomains(false))
                        // O navegador só pode guardar o site. O resto não, para o Voltar não mostrar clientes depois de Sair.
                        .cacheControl(guardar -> guardar.disable())
                        .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                                new NegatedRequestMatcher(SITE), new CacheControlHeadersWriter())))
                .build();
    }

    /**
     * O Spring Security recusa um endereço malformado, como /agendar.html;a, antes de procurar a rota. Para quem está no
     * navegador, é só mais um que não existe.
     */
    @Bean
    RequestRejectedHandler enderecoMalformado(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver erros) {
        RequestRejectedHandler recusar = new HttpStatusRequestRejectedHandler();
        return (pedido, resposta, recusa) -> {
            if (Navegacao.esperaUmaPagina(pedido)) {
                erros.resolveException(pedido, resposta, null, naoExiste(pedido));
            } else {
                recusar.handle(pedido, resposta, recusa);
            }
        };
    }

    /** O id da sessão já é um texto simples. Em Base64, um cookie inventado viraria bytes que o banco não aceita. */
    @Bean
    DefaultCookieSerializerCustomizer cookieDaSessao() {
        return cookie -> cookie.setUseBase64Encoding(false);
    }

    /**
     * Uma página leva ao login e volta para ela depois. Uma chamada da API recebe o erro 401 em JSON. Só o endereço que
     * não existe responde 404.
     */
    private static AuthenticationEntryPoint pedirLogin(Enderecos enderecos, HandlerExceptionResolver erros) {
        return (pedido, resposta, erro) -> {
            if (!enderecos.existe(pedido)) {
                erros.resolveException(pedido, resposta, null, naoExiste(pedido));
            } else if (Navegacao.esperaUmaPagina(pedido)) {
                resposta.setStatus(HttpStatus.FOUND.value());
                resposta.setHeader(HttpHeaders.LOCATION, UriComponentsBuilder.fromPath(PAGINA_DE_LOGIN)
                        .queryParam("voltar", "{pagina}").encode().buildAndExpand(paginaPedida(pedido)).toUriString());
            } else {
                erros.resolveException(pedido, resposta, null, erro);
            }
        };
    }

    private static NoResourceFoundException naoExiste(HttpServletRequest pedido) {
        return new NoResourceFoundException(
                HttpMethod.valueOf(pedido.getMethod()), pedido.getRequestURI(), pedido.getRequestURI());
    }

    private static String paginaPedida(HttpServletRequest pedido) {
        String parametros = pedido.getQueryString();
        return pedido.getRequestURI() + (parametros == null ? "" : "?" + parametros);
    }

    /** Como no Spring, onde o GET vale, vale também o HEAD, que é o GET sem o conteúdo. */
    private static RequestMatcher rotas(HttpMethod metodo, String... caminhos) {
        List<HttpMethod> metodos = metodo == GET ? List.of(GET, HEAD) : List.of(metodo);
        return new OrRequestMatcher(Stream.of(caminhos).flatMap(caminho -> metodos.stream()
                .<RequestMatcher>map(cada -> PathPatternRequestMatcher.withDefaults().matcher(cada, caminho))).toList());
    }
}
