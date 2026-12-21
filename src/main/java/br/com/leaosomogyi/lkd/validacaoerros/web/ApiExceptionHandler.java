package br.com.leaosomogyi.lkd.validacaoerros.web;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Exceção → ProblemDetail (RFC 9457). A classe base do Spring já sabe responder a todas as exceções do MVC (405, 415, 404 de
 * rota, conversão de parâmetro...) e a qualquer {@code ErrorResponseException}: por isso NÃO há aqui handler para
 * {@code ProductNotFoundException}, {@code DuplicateSkuException} ou {@code InvalidApiKeyException}.
 * <p>
 * O que sobra para escrever à mão:
 * <ol>
 *   <li>o {@code errors} por campo (peça 3), que o ASP.NET Core entrega pronto com o {@code [ApiController]};</li>
 *   <li>o texto do JSON inválido e o 500 genérico (peças 5 e 6);</li>
 *   <li>{@code type}, {@code instance} e {@code correlationId}, num gancho só: {@link #createResponseEntity}. No .NET é o
 *   {@code CustomizeProblemDetails} do {@code AddProblemDetails()}.</li>
 * </ol>
 * Com {@code spring.mvc.problemdetails.enabled=true} o Boot registraria uma versão básica desta classe; como já existe um
 * {@link ResponseEntityExceptionHandler} no contexto, ele recua e usa a nossa.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** Seções da RFC 9110: os mesmos links que o ASP.NET Core usa por padrão. O Spring não preenche o {@code type}. */
    private static final Map<Integer, URI> TYPES = Map.of(
            400, URI.create("https://tools.ietf.org/html/rfc9110#section-15.5.1"),
            401, URI.create("https://tools.ietf.org/html/rfc9110#section-15.5.2"),
            404, URI.create("https://tools.ietf.org/html/rfc9110#section-15.5.5"),
            405, URI.create("https://tools.ietf.org/html/rfc9110#section-15.5.6"),
            406, URI.create("https://tools.ietf.org/html/rfc9110#section-15.5.7"),
            409, URI.create("https://tools.ietf.org/html/rfc9110#section-15.5.10"),
            415, URI.create("https://tools.ietf.org/html/rfc9110#section-15.5.16"),
            500, URI.create("https://tools.ietf.org/html/rfc9110#section-15.6.1"));

    // ---------------------------------------------------------------------------------------------
    // Peça 3: o 400 com a lista de campos (à mão no Spring, pronto no .NET)
    // ---------------------------------------------------------------------------------------------

    /**
     * {@code @Valid @RequestBody}. Sem este override, a resposta seria só {@code detail: "Invalid request content."}: os
     * campos estão na exceção, mas o Spring não os publica por conta própria.
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                  HttpHeaders headers,
                                                                  HttpStatusCode status,
                                                                  WebRequest request) {
        Map<String, List<String>> errors = new TreeMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            // O campo é o nome do componente do record: já sai em camelCase, sem conversão.
            add(errors, error.getField(), error);
        }
        return validationProblem(ex, errors, headers, status, request);
    }

    /**
     * Constraints direto no parâmetro ({@code @Min}/{@code @Max} no {@code limit}): outra exceção, outra estrutura, mesmo
     * formato de saída. O nome do parâmetro só existe em runtime por causa da flag {@code -parameters} do javac, que o
     * {@code spring-boot-starter-parent} liga.
     */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
                                                                            HttpHeaders headers,
                                                                            HttpStatusCode status,
                                                                            WebRequest request) {
        Map<String, List<String>> errors = new TreeMap<>();
        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                add(errors, result.getMethodParameter().getParameterName(), error);
            }
        }
        return validationProblem(ex, errors, headers, status, request);
    }

    private static void add(Map<String, List<String>> errors, String field, MessageSourceResolvable error) {
        errors.computeIfAbsent(field, key -> new ArrayList<>()).add(error.getDefaultMessage());
    }

    private ResponseEntity<Object> validationProblem(Exception ex, Map<String, List<String>> errors, HttpHeaders headers,
                                                     HttpStatusCode status, WebRequest request) {
        // O Bean Validation não garante a ordem das violações: TreeMap + sort deixam a resposta estável (e igual ao .NET).
        errors.values().forEach(Collections::sort);

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "See the 'errors' field for details.");
        problem.setTitle("One or more validation errors occurred.");
        problem.setProperty("errors", errors);
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    // ---------------------------------------------------------------------------------------------
    // Peças 5 e 6: JSON inválido e 500
    // ---------------------------------------------------------------------------------------------

    /**
     * JSON quebrado, tipo errado ({@code "price":"abc"}) e corpo vazio chegam como a MESMA exceção. A mensagem do Jackson
     * cita classes internas, então não vai para o cliente.
     */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
                                                                  HttpHeaders headers,
                                                                  HttpStatusCode status,
                                                                  WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status,
                "The request body is not valid JSON for this endpoint.");
        problem.setTitle("Invalid JSON");
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    /** O único {@code @ExceptionHandler} do projeto: tudo o que ninguém previu vira 500, com os detalhes só no log. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
        log.error("Unhandled exception on {}", request.getDescription(false), ex);

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred.");
        return handleExceptionInternal(ex, problem, new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    // ---------------------------------------------------------------------------------------------
    // O gancho único: todo ProblemDetail passa por aqui
    // ---------------------------------------------------------------------------------------------

    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers, HttpStatusCode statusCode,
                                                          WebRequest request) {
        if (body instanceof ProblemDetail problem && request instanceof ServletWebRequest servletWebRequest) {
            enrich(problem, servletWebRequest.getRequest());
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    private static void enrich(ProblemDetail problem, HttpServletRequest request) {
        if (problem.getType() == null) {
            problem.setType(TYPES.get(problem.getStatus()));
        }
        if (problem.getInstance() == null) {
            try {
                problem.setInstance(URI.create(request.getRequestURI())); // só o caminho, sem a query string
            } catch (IllegalArgumentException ignored) {
                // caminho com caracteres que não formam uma URI válida: segue sem "instance"
            }
        }
        problem.setProperty("correlationId", CorrelationIdFilter.current(request));
    }
}
