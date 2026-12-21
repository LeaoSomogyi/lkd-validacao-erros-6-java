package br.com.leaosomogyi.lkd.validacaoerros.domain;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * SKU já usado por outro produto: 409 com a extensão {@code sku}. Lançada pelo repository quando o índice único
 * {@code sku_unique} recusa a escrita. Como a {@link ProductNotFoundException}, não tem {@code @ExceptionHandler}.
 */
public class DuplicateSkuException extends ErrorResponseException {

    public DuplicateSkuException(String sku) {
        super(HttpStatus.CONFLICT, problem(sku), null);
    }

    private static ProblemDetail problem(String sku) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "A product with SKU '" + sku + "' already exists.");
        problem.setTitle("SKU already exists");
        // Extensão da RFC 9457: sai na raiz do JSON, ao lado de title e detail.
        problem.setProperty("sku", sku);
        return problem;
    }
}
