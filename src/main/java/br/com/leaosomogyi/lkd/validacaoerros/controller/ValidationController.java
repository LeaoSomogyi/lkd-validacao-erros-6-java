package br.com.leaosomogyi.lkd.validacaoerros.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.leaosomogyi.lkd.validacaoerros.dto.ValidationEngineResponse;

/**
 * Qual motor de validação está ativo. Aqui é sempre o Bean Validation; no .NET a configuração escolhe entre
 * {@code data-annotations} e {@code fluent-validation}, e o smoke e o k6 usam esta rota para saber quem respondeu.
 */
@RestController
public class ValidationController {

    static final String ENGINE = "bean-validation";

    @GetMapping("/api/validation")
    public ValidationEngineResponse engine() {
        return new ValidationEngineResponse(ENGINE);
    }
}
