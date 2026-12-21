package br.com.leaosomogyi.lkd.validacaoerros;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** Peças 5 a 7: erros que nascem no framework (ou antes do controller) e a ordem em que eles aparecem. */
class FrameworkErrorsApiTest extends AbstractApplicationTest {

    // ------------------------------------------------------------------------------------ 401

    @Test
    void missingKeyWithInvalidBodyIs401AndNot400() throws Exception {
        ResultActions result = mvc.perform(post("/api/products")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"));

        expectProblem(result, 401, "15.5.2", "Unauthorized", "/api/products");
        result.andExpect(jsonPath("$.detail").value("Missing X-Api-Key header."));
    }

    @Test
    void missingKeyWithBrokenJsonIs401AndNot400() throws Exception {
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content("{\"name\":"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongKeyIs401() throws Exception {
        ResultActions result = mvc.perform(post("/api/products").header("X-Api-Key", "errada")
                .contentType(MediaType.APPLICATION_JSON).content(product("KB-001")));

        expectProblem(result, 401, "15.5.2", "Unauthorized", "/api/products");
        result.andExpect(jsonPath("$.detail").value("Invalid X-Api-Key header."));
    }

    // ------------------------------------------------------------------------------------ 400, 415, 405, 404

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\":",
            "{\"name\":\"Teclado\",\"sku\":\"KB-001\",\"price\":\"abc\",\"stock\":1}",
            "",
            "null"})
    void unreadableBodyIsInvalidJsonWithoutErrors(String body) throws Exception {
        ResultActions result = postProduct(body);

        expectProblem(result, 400, "15.5.1", "Invalid JSON", "/api/products");
        result.andExpect(jsonPath("$.detail").value("The request body is not valid JSON for this endpoint."))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void textPlainIs415() throws Exception {
        ResultActions result = mvc.perform(post("/api/products").header("X-Api-Key", KEY)
                .contentType(MediaType.TEXT_PLAIN).content("oi"));

        expectProblem(result, 415, "15.5.16", "Unsupported Media Type", "/api/products");
    }

    /** O 405 sai do HandlerMapping, antes do interceptor: com ou sem chave, a resposta é a mesma. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void patchIs405WithAllow(boolean withKey) throws Exception {
        var request = patch("/api/products/{id}", MISSING_ID).contentType(MediaType.APPLICATION_JSON).content("{}");
        if (withKey) {
            request.header("X-Api-Key", KEY);
        }
        ResultActions result = mvc.perform(request);

        expectProblem(result, 405, "15.5.6", "Method Not Allowed", "/api/products/" + MISSING_ID);
        result.andExpect(header().string("Allow", containsString("GET")))
                .andExpect(header().string("Allow", containsString("PUT")))
                .andExpect(header().string("Allow", containsString("DELETE")));
    }

    @Test
    void unknownRouteIs404() throws Exception {
        ResultActions result = mvc.perform(get("/api/nada"));

        expectProblem(result, 404, "15.5.5", "Not Found", "/api/nada");
    }

    // ------------------------------------------------------------------------------------ 500

    @Test
    void unhandledExceptionIs500WithoutLeakingTheMessage() throws Exception {
        ResultActions result = mvc.perform(get("/api/errors/boom"));

        expectProblem(result, 500, "15.6.1", "Internal Server Error", "/api/errors/boom");
        result.andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                .andExpect(content().string(not(containsString("falha proposital"))));
    }

    // ------------------------------------------------------------------------------------ campos comuns

    @Test
    void correlationIdAndInstanceComeFromTheRequest() throws Exception {
        mvc.perform(get("/api/products?limit=0").header("X-Correlation-Id", "teste-123"))
                .andExpect(header().string("X-Correlation-Id", "teste-123"))
                .andExpect(jsonPath("$.correlationId").value("teste-123"))
                .andExpect(jsonPath("$.instance").value("/api/products")); // sem a query string
    }

    @Test
    void unsafeCorrelationIdIsReplacedByAUuid() throws Exception {
        mvc.perform(get("/health").header("X-Correlation-Id", "com espaço"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stack").value("spring-boot-4"))
                .andExpect(header().string("X-Correlation-Id",
                        matchesPattern("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")));
    }
}
