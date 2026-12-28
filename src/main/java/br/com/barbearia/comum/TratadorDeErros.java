package br.com.barbearia.comum;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Transforma as exceções em respostas JSON padronizadas (RFC 9457). */
@RestControllerAdvice
public class TratadorDeErros extends ResponseEntityExceptionHandler {

    private static final MediaType PAGINA = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);

    private final Paginas paginas;

    public TratadorDeErros(Paginas paginas) {
        this.paginas = paginas;
    }

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    ProblemDetail naoEncontrado(RecursoNaoEncontradoException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(ConflitoException.class)
    ProblemDetail conflito(ConflitoException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(RegraNegocioException.class)
    ProblemDetail regraDeNegocio(RegraNegocioException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(422), ex.getMessage());
    }

    @ExceptionHandler(MuitasTentativasException.class)
    ResponseEntity<ProblemDetail> muitasTentativas(MuitasTentativasException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getEspera().toSeconds()))
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage()));
    }

    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail semLogin(AuthenticationException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Entre na área da barbearia para continuar.");
    }

    /** A mensagem é a mesma para usuário ou senha: não revela qual dos dois está errado. */
    @ExceptionHandler(BadCredentialsException.class)
    ProblemDetail loginErrado(BadCredentialsException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Usuário ou senha incorretos.");
    }

    /** Erros demais no login. O tempo de espera vem na causa. */
    @ExceptionHandler(LockedException.class)
    ResponseEntity<ProblemDetail> loginTravado(LockedException ex) {
        return muitasTentativas((MuitasTentativasException) ex.getCause());
    }

    @ExceptionHandler(DisabledException.class)
    ProblemDetail loginSemConfiguracao(DisabledException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "A área está bloqueada porque o usuário e a senha ainda não foram definidos. O log da API diz o que falta.");
    }

    /** O pedido veio sem o token contra CSRF, ou com um antigo. Esta resposta já traz um novo. */
    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail semToken(AccessDeniedException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN,
                "O pedido foi recusado por segurança. Tente de novo.");
    }

    /**
     * Última defesa: o banco recusou, por exemplo em dois cadastros simultâneos. Quando dois agendamentos chegam
     * no mesmo instante, um pode travar o outro (deadlock). O PostgreSQL desfaz um deles com um erro de trava.
     */
    @ExceptionHandler({DataIntegrityViolationException.class, PessimisticLockingFailureException.class})
    ProblemDetail recusadoPeloBanco(DataAccessException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Os dados conflitam com um registro existente.");
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(NoResourceFoundException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return esperaUmaPagina(request) ? paginaNaoEncontrada() : handleExceptionInternal(ex,
                ProblemDetail.forStatusAndDetail(status, "Esse endereço não existe."), headers, status, request);
    }

    /** Um endereço que só recebe dados não tem página para mostrar. */
    @Override
    protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(HttpRequestMethodNotSupportedException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return esperaUmaPagina(request) ? paginaNaoEncontrada()
                : super.handleHttpRequestMethodNotSupported(ex, headers, status, request);
    }

    private static boolean esperaUmaPagina(WebRequest request) {
        return Navegacao.esperaUmaPagina(((ServletWebRequest) request).getRequest());
    }

    private ResponseEntity<Object> paginaNaoEncontrada() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(PAGINA).body(paginas.naoEncontrada());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> campos = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(erro -> campos.putIfAbsent(erro.getField(), erro.getDefaultMessage()));

        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status, "Confira os campos enviados.");
        problema.setProperty("campos", campos);
        return handleExceptionInternal(ex, problema, headers, status, request);
    }
}
