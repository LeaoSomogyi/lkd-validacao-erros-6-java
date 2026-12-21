package br.com.leaosomogyi.lkd.validacaoerros.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Corpo de POST e PUT em /api/products, com as regras declaradas ao lado de cada campo (peça 1). O springdoc lê as mesmas
 * anotações e leva {@code maxLength}, {@code pattern} e os limites numéricos para o OpenAPI.
 * <p>
 * Duas regras do Bean Validation explicam o resto:
 * <ul>
 *   <li><b>{@code null} é válido para todo mundo</b>, menos para {@code @NotNull}/{@code @NotBlank}/{@code @NotEmpty}. Por
 *   isso cada campo tem "obrigatório" + "formato", e campo ausente devolve UMA mensagem só.</li>
 *   <li><b>Tipos wrapper</b> ({@code BigDecimal}, {@code Integer}): com {@code int}, um campo ausente não chegaria como
 *   {@code null}. No .NET é igual ({@code decimal?}/{@code int?}).</li>
 * </ul>
 */
public record ProductRequest(

        // .NET: [Required] + [MaxLength(100)]          | FluentValidation: NotEmpty() + MaximumLength(100)
        @Schema(example = "Teclado")
        @NotBlank(message = "name is required")
        @Size(max = 100, message = "name must have at most 100 characters")
        String name,

        // .NET: [Required] + [RegularExpression(...)]  | FluentValidation: NotEmpty() + Matches(...).When(...)
        // O "^$|" no começo aceita a string vazia: o @Pattern só ignora null, e sem isso "" daria duas mensagens
        // (o [RegularExpression] do .NET já ignora vazio). "   " não é vazio, então dá as duas nos dois lados.
        // Para o @Pattern, ^ e $ sobram (ele usa matches(), que exige a string inteira). Estão aqui pelo OpenAPI: lá a regex
        // não é ancorada, e uma alternativa vazia sem âncora casaria com qualquer texto.
        @Schema(example = "KB-001")
        @NotBlank(message = "sku is required")
        @Pattern(regexp = "^$|^[A-Z0-9-]{3,20}$", message = "sku must be 3 to 20 characters: A-Z, 0-9 or '-'")
        String sku,

        // .NET: [Required] + [Range(MinimumIsExclusive)] + [DecimalDigits(6, 2)] à mão | FluentValidation: NotNull() +
        // GreaterThan(0) + PrecisionScale(8, 2, ignoreTrailingZeros: true)
        // Zeros à direita (199.900) passam por causa do BigDecimalDigitsValidator: ver o motivo lá.
        @Schema(example = "199.90")
        @NotNull(message = "price is required")
        @DecimalMin(value = "0", inclusive = false, message = "price must be greater than 0")
        @Digits(integer = 6, fraction = 2, message = "price must have at most 6 integer digits and 2 decimals")
        BigDecimal price,

        // .NET: [Required] + [Range(0, 100000)]        | FluentValidation: NotNull() + InclusiveBetween(0, 100000)
        @Schema(example = "10")
        @NotNull(message = "stock is required")
        @Min(value = 0, message = "stock must be between 0 and 100000")
        @Max(value = 100000, message = "stock must be between 0 and 100000")
        Integer stock) {
}
