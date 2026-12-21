package br.com.leaosomogyi.lkd.validacaoerros.controller;

import java.net.URI;
import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import br.com.leaosomogyi.lkd.validacaoerros.config.OpenApiConfig;
import br.com.leaosomogyi.lkd.validacaoerros.dto.ProductRequest;
import br.com.leaosomogyi.lkd.validacaoerros.dto.ProductResponse;
import br.com.leaosomogyi.lkd.validacaoerros.service.ProductService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * CRUD do catálogo. Repare no que NÃO existe aqui: nenhum {@code if (invalido)}, nenhum try/catch, nenhum
 * {@code ResponseEntity.status(404)}. Validação é anotação; 404 e 409 nascem como exceção no service e no repository; e
 * tudo vira ProblemDetail no {@link br.com.leaosomogyi.lkd.validacaoerros.web.ApiExceptionHandler}.
 * <p>
 * PEGADINHA: não coloque {@code @Validated} nesta CLASSE. Desde o Spring 6.1 o MVC valida sozinho os parâmetros com
 * anotação de constraint ({@code limit}) e lança {@code HandlerMethodValidationException} (400). Com
 * {@code @Validated} na classe, ele cede a vez para o proxy AOP, a exceção passa a ser
 * {@code ConstraintViolationException} e, sem um handler para ela, o cliente recebe 500.
 */
@RestController
@RequestMapping("/api/products")
public class ProductController {

    private static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;

    private final ProductService service;

    public ProductController(ProductService service) {
        this.service = service;
    }

    /** No .NET: {@code [FromQuery, Range(1, 100)] int limit = 20}. */
    @GetMapping
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "limit fora de [1, 100]",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public List<ProductResponse> list(
            @RequestParam(name = "limit", defaultValue = "20")
            @Min(value = 1, message = "limit must be between 1 and 100")
            @Max(value = 100, message = "limit must be between 1 and 100")
            int limit) {
        return service.findAll(limit);
    }

    @GetMapping("/{id}")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Produto inexistente (ou id que não é um ObjectId)",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ProductResponse get(@PathVariable("id") String id) {
        return service.findById(id);
    }

    @PostMapping
    @SecurityRequirement(name = OpenApiConfig.API_KEY_SCHEME)
    @ApiResponse(responseCode = "201", description = "Created", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Campos inválidos (extensão errors) ou JSON inválido",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Header X-Api-Key ausente ou errado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "SKU já existe (extensão sku)",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "415", description = "Content-Type diferente de application/json",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        ProductResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @SecurityRequirement(name = OpenApiConfig.API_KEY_SCHEME)
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Campos inválidos (extensão errors) ou JSON inválido",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Header X-Api-Key ausente ou errado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Produto inexistente",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "O SKU já é de OUTRO produto (extensão sku)",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ProductResponse update(@PathVariable("id") String id, @Valid @RequestBody ProductRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @SecurityRequirement(name = OpenApiConfig.API_KEY_SCHEME)
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "401", description = "Header X-Api-Key ausente ou errado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Produto inexistente",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<Void> delete(@PathVariable("id") String id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
