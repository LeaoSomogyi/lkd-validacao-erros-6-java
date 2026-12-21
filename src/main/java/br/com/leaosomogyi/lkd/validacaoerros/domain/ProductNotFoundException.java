package br.com.leaosomogyi.lkd.validacaoerros.domain;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * Peça 4: a exceção que já sabe o próprio erro. Ao estender {@link ErrorResponseException}, ela carrega o
 * {@link ProblemDetail} pronto, e o {@code ResponseEntityExceptionHandler} do Spring a renderiza sem nenhum
 * {@code @ExceptionHandler} escrito para ela.
 * <p>
 * No .NET o mesmo mapeamento fica fora da exceção, num {@code switch} dentro do {@code GlobalExceptionHandler :
 * IExceptionHandler}. O preço do atalho do Spring: esta classe de domínio conhece HTTP. Se isso incomodar no seu projeto,
 * use uma exceção pura e um {@code @ExceptionHandler}.
 * <p>
 * PEGADINHA: title e detail podem ser trocados pelo {@code MessageSource}, se alguém criar um {@code messages.properties}
 * com a chave {@code problemDetail.title.<nome completo desta classe>}. É o gancho de tradução; aqui não é usado.
 */
public class ProductNotFoundException extends ErrorResponseException {

    public ProductNotFoundException(String id) {
        super(HttpStatus.NOT_FOUND, problem(id), null);
    }

    private static ProblemDetail problem(String id) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND,
                "Product '" + id + "' was not found.");
        problem.setTitle("Product not found");
        return problem;
    }
}
