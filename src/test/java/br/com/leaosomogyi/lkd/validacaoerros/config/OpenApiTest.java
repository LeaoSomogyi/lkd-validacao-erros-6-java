package br.com.leaosomogyi.lkd.validacaoerros.config;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

import br.com.leaosomogyi.lkd.validacaoerros.AbstractApplicationTest;

/** Swagger/OpenAPI: o padrão da série e, neste post, as regras de validação chegando sozinhas ao documento. */
class OpenApiTest extends AbstractApplicationTest {

    @Test
    void documentIsPublicAndDescribesTheApi() throws Exception {
        mvc.perform(get("/openapi/v1.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("lkd-validacao-erros-6-java"))
                .andExpect(jsonPath("$.info.version").value("v1"))
                .andExpect(jsonPath("$.info.description",
                        containsString("https://github.com/LeaoSomogyi/lkd-validacao-erros-6-net")))
                .andExpect(jsonPath("$.components.securitySchemes.ApiKey.type").value("apiKey"))
                .andExpect(jsonPath("$.components.securitySchemes.ApiKey.in").value("header"))
                .andExpect(jsonPath("$.components.securitySchemes.ApiKey.name").value("X-Api-Key"))
                .andExpect(jsonPath("$.paths['/api/validation'].get").exists())
                .andExpect(jsonPath("$.paths['/api/errors/boom'].get").exists())
                .andExpect(jsonPath("$.paths['/api/products/{id}'].patch").doesNotExist());
    }

    @Test
    void validationAnnotationsReachTheSchema() throws Exception {
        String properties = "$.components.schemas.ProductRequest.properties";
        mvc.perform(get("/openapi/v1.json"))
                .andExpect(jsonPath(properties + ".name.example").value("Teclado"))
                .andExpect(jsonPath(properties + ".name.maxLength").value(100))
                .andExpect(jsonPath(properties + ".sku.pattern").value("^$|^[A-Z0-9-]{3,20}$"))
                .andExpect(jsonPath(properties + ".price.exclusiveMinimum").value(0))
                .andExpect(jsonPath(properties + ".stock.minimum").value(0))
                .andExpect(jsonPath(properties + ".stock.maximum").value(100000));
    }

    @Test
    void errorResponsesAreDocumentedAsProblemJson() throws Exception {
        String post = "$.paths['/api/products'].post.responses";
        mvc.perform(get("/openapi/v1.json"))
                .andExpect(jsonPath(post, hasKey("201")))
                .andExpect(jsonPath(post, not(hasKey("200"))))
                .andExpect(jsonPath(post + "['400'].content", hasKey("application/problem+json")))
                .andExpect(jsonPath(post + "['401'].content", hasKey("application/problem+json")))
                .andExpect(jsonPath(post + "['409'].content", hasKey("application/problem+json")))
                .andExpect(jsonPath("$.paths['/api/products'].get.responses", hasKey("200")))
                .andExpect(jsonPath("$.paths['/api/products'].get.responses", hasKey("400")))
                .andExpect(jsonPath("$.paths['/api/products/{id}'].put.responses", hasKey("404")))
                .andExpect(jsonPath("$.paths['/api/products/{id}'].put.responses", hasKey("409")))
                .andExpect(jsonPath("$.paths['/api/products/{id}'].delete.responses", hasKey("204")));
    }

    @Test
    void onlyWriteOperationsRequireTheApiKey() throws Exception {
        mvc.perform(get("/openapi/v1.json"))
                .andExpect(jsonPath("$.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/products'].post.security[0]", hasKey("ApiKey")))
                .andExpect(jsonPath("$.paths['/api/products/{id}'].put.security[0]", hasKey("ApiKey")))
                .andExpect(jsonPath("$.paths['/api/products/{id}'].delete.security[0]", hasKey("ApiKey")))
                .andExpect(jsonPath("$.paths['/api/products'].get.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/products/{id}'].get.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/validation'].get.security").doesNotExist());
    }

    @Test
    void swaggerRedirectsToTheUi() throws Exception {
        mvc.perform(get("/swagger"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/swagger-ui/index.html"));
    }
}
