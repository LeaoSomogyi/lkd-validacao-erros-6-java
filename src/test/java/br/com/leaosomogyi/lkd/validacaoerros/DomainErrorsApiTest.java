package br.com.leaosomogyi.lkd.validacaoerros;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** Peça 4: CRUD, 404 e 409 vindos de exceções que carregam o próprio ProblemDetail. */
class DomainErrorsApiTest extends AbstractApplicationTest {

    @Test
    void createReadUpdateDelete() throws Exception {
        postProduct(product("KB-002"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/products/")))
                .andExpect(content().string(containsString("\"price\":199.90")));

        String id = createProduct("KB-001");
        mvc.perform(get("/api/products/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("KB-001"))
                .andExpect(jsonPath("$.createdAt", endsWith("Z")));

        mvc.perform(delete("/api/products/{id}", id).header("X-Api-Key", KEY)).andExpect(status().isNoContent());
        expectNotFound(mvc.perform(delete("/api/products/{id}", id).header("X-Api-Key", KEY)), id);
    }

    @Test
    void unknownIdIs404() throws Exception {
        expectNotFound(mvc.perform(get("/api/products/{id}", MISSING_ID)), MISSING_ID);
        expectNotFound(putProduct(MISSING_ID, product("KB-001")), MISSING_ID);
    }

    @Test
    void idThatIsNotAnObjectIdIs404() throws Exception {
        expectNotFound(mvc.perform(get("/api/products/{id}", "nao-e-objectid")), "nao-e-objectid");
    }

    @Test
    void postWithAnExistingSkuIs409() throws Exception {
        createProduct("KB-001");

        expectConflict(postProduct(product("KB-001")), "/api/products");
    }

    @Test
    void putToTheSkuOfAnotherProductIs409() throws Exception {
        createProduct("KB-001");
        String other = createProduct("KB-002");

        expectConflict(putProduct(other, product("KB-001")), "/api/products/" + other);
        // Nada foi gravado pela metade.
        mvc.perform(get("/api/products/{id}", other)).andExpect(jsonPath("$.sku").value("KB-002"));
    }

    @Test
    void putKeepingItsOwnSkuIs200() throws Exception {
        String id = createProduct("KB-001");

        putProduct(id, "{\"name\":\"Teclado 2\",\"sku\":\"KB-001\",\"price\":149.90,\"stock\":5}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Teclado 2"))
                .andExpect(jsonPath("$.stock").value(5));
    }

    private static void expectNotFound(ResultActions result, String id) throws Exception {
        expectProblem(result, 404, "15.5.5", "Product not found", "/api/products/" + id);
        result.andExpect(jsonPath("$.detail").value("Product '" + id + "' was not found."));
    }

    private static void expectConflict(ResultActions result, String instance) throws Exception {
        expectProblem(result, 409, "15.5.10", "SKU already exists", instance);
        result.andExpect(jsonPath("$.detail").value("A product with SKU 'KB-001' already exists."))
                .andExpect(jsonPath("$.sku").value("KB-001"));
    }
}
