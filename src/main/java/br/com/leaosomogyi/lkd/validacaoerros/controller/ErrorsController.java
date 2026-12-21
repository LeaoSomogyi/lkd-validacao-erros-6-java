package br.com.leaosomogyi.lkd.validacaoerros.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;

/** Peça 6: uma exceção que ninguém trata, para mostrar o 500 genérico (a mensagem só aparece no log). */
@RestController
public class ErrorsController {

    @GetMapping("/api/errors/boom")
    @ApiResponse(responseCode = "500", description = "Erro não tratado, sem vazar a mensagem da exceção",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public void boom() {
        throw new IllegalStateException("boom: falha proposital para mostrar o 500");
    }
}
