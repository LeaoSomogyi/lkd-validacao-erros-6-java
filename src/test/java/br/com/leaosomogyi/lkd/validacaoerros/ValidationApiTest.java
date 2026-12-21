package br.com.leaosomogyi.lkd.validacaoerros;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import br.com.leaosomogyi.lkd.validacaoerros.domain.Product;

/**
 * Peças 1 e 3: os casos de referência da spec, com as MESMAS mensagens do repo .NET (que roda estes casos nos dois
 * motores, DataAnnotations e FluentValidation).
 */
class ValidationApiTest extends AbstractApplicationTest {

    private static final String SKU_FORMAT = "sku must be 3 to 20 characters: A-Z, 0-9 or '-'";
    private static final String PRICE_DIGITS = "price must have at most 6 integer digits and 2 decimals";
    private static final String STOCK_RANGE = "stock must be between 0 and 100000";

    static Stream<Arguments> invalidBodies() {
        return Stream.of(
                arguments("caso 1: vazios e negativos",
                        "{\"name\":\"\",\"sku\":\"\",\"price\":0,\"stock\":-1}",
                        Map.of("name", List.of("name is required"),
                                "sku", List.of("sku is required"),
                                "price", List.of("price must be greater than 0"),
                                "stock", List.of(STOCK_RANGE))),
                arguments("caso 2: corpo {}",
                        "{}",
                        Map.of("name", List.of("name is required"),
                                "sku", List.of("sku is required"),
                                "price", List.of("price is required"),
                                "stock", List.of("stock is required"))),
                arguments("caso 3: tamanho, formato, dígitos e faixa",
                        "{\"name\":\"" + "a".repeat(101) + "\",\"sku\":\"kb 1\",\"price\":1234567.891,\"stock\":100001}",
                        Map.of("name", List.of("name must have at most 100 characters"),
                                "sku", List.of(SKU_FORMAT),
                                "price", List.of(PRICE_DIGITS),
                                "stock", List.of(STOCK_RANGE))),
                arguments("caso 4: só espaços (sku com as duas mensagens)",
                        "{\"name\":\"   \",\"sku\":\"   \",\"price\":-1,\"stock\":0}",
                        Map.of("name", List.of("name is required"),
                                "sku", List.of("sku is required", SKU_FORMAT),
                                "price", List.of("price must be greater than 0"))),
                arguments("caso 5: três casas decimais",
                        "{\"name\":\"Teclado\",\"sku\":\"KB-001\",\"price\":0.001,\"stock\":0}",
                        Map.of("price", List.of(PRICE_DIGITS))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidBodies")
    void invalidBodyIs400WithTheErrorsByField(String name, String body, Map<String, List<String>> expected)
            throws Exception {
        ResultActions result = postProduct(body);

        expectProblem(result, 400, "15.5.1", "One or more validation errors occurred.", "/api/products");
        result.andExpect(jsonPath("$.detail").value("See the 'errors' field for details."));
        String json = result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Map<String, List<String>> errors = JsonPath.read(json, "$.errors");
        // As mensagens de cada campo já vêm em ordem alfabética, então a comparação exata também confere a ordem.
        assertThat(errors).isEqualTo(expected);
    }

    @Test
    void errorsComeInAlphabeticalOrder() throws Exception {
        postProduct("{\"stock\":0,\"sku\":\"   \",\"price\":-1,\"name\":\"   \"}")
                .andExpect(content().string(containsString("\"errors\":{\"name\":[\"name is required\"],"
                        + "\"price\":[\"price must be greater than 0\"],"
                        + "\"sku\":[\"sku is required\",\"" + SKU_FORMAT + "\"]}")));
    }

    /** Caso 6: zeros à direita não contam como casas decimais, e a escala digitada é preservada na resposta. */
    @Test
    void trailingZerosAreValid() throws Exception {
        postProduct("{\"name\":\"Teclado\",\"sku\":\"KB-001\",\"price\":199.900,\"stock\":0}")
                .andExpect(status().isCreated())
                .andExpect(content().string(containsString("\"price\":199.900")));
    }

    @Test
    void putUsesTheSameRules() throws Exception {
        String id = createProduct("KB-001");
        ResultActions result = putProduct(id, "{\"name\":\"Teclado\",\"sku\":\"x\",\"price\":1,\"stock\":1}");

        expectProblem(result, 400, "15.5.1", "One or more validation errors occurred.", "/api/products/" + id);
        result.andExpect(jsonPath("$.errors.sku[0]").value(SKU_FORMAT));
    }

    // ------------------------------------------------------------------------------------ parâmetro limit

    @ParameterizedTest
    @ValueSource(strings = {"0", "101", "-5"})
    void limitOutOfRangeIs400(String limit) throws Exception {
        ResultActions result = mvc.perform(get("/api/products").param("limit", limit));

        expectProblem(result, 400, "15.5.1", "One or more validation errors occurred.", "/api/products");
        result.andExpect(jsonPath("$.detail").value("See the 'errors' field for details."))
                .andExpect(jsonPath("$.errors.limit", hasSize(1)))
                .andExpect(jsonPath("$.errors.limit[0]").value("limit must be between 1 and 100"));
    }

    @Test
    void limitDefaultsTo20() throws Exception {
        for (int i = 0; i < 25; i++) {
            repository().insert(new Product("Produto " + i, "SKU-" + i, BigDecimal.TEN, i, Instant.EPOCH));
        }
        mvc.perform(get("/api/products")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(20)));
        mvc.perform(get("/api/products").param("limit", "100")).andExpect(jsonPath("$", hasSize(25)));
        mvc.perform(get("/api/products").param("limit", "1")).andExpect(jsonPath("$", hasSize(1)));
    }

    /** Aqui o erro é de conversão, antes da validação: 400 com o corpo padrão do Spring, sem {@code errors}. */
    @Test
    void limitThatIsNotANumberIs400() throws Exception {
        ResultActions result = mvc.perform(get("/api/products").param("limit", "abc"));

        expectProblem(result, 400, "15.5.1", "Bad Request", "/api/products");
        result.andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void engineIsBeanValidation() throws Exception {
        mvc.perform(get("/api/validation"))
                .andExpect(status().isOk())
                .andExpect(content().string("{\"engine\":\"bean-validation\"}"));
    }
}
