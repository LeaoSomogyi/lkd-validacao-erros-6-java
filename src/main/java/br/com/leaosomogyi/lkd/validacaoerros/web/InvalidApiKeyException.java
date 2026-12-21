package br.com.leaosomogyi.lkd.validacaoerros.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * 401 lançado pelo {@link ApiKeyInterceptor}. Também carrega o próprio ProblemDetail; o title ({@code Unauthorized}) é o
 * nome padrão do status, que o Spring preenche sozinho.
 */
public class InvalidApiKeyException extends ErrorResponseException {

    public InvalidApiKeyException(String detail) {
        super(HttpStatus.UNAUTHORIZED, ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, detail), null);
    }
}
