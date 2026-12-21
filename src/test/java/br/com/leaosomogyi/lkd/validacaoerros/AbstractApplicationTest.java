package br.com.leaosomogyi.lkd.validacaoerros;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import br.com.leaosomogyi.lkd.validacaoerros.config.SkuIndexInitializer;
import br.com.leaosomogyi.lkd.validacaoerros.repository.InMemoryProductRepository;
import br.com.leaosomogyi.lkd.validacaoerros.repository.ProductRepository;

/**
 * Base dos testes com o contexto INTEIRO ({@code @SpringBootTest}): filtro, interceptor, validação, advice e springdoc,
 * como em produção. É o que interessa neste post: ver por onde o erro passa.
 * <p>
 * Sem Mongo no ar. O repository é trocado por um fake em memória ({@code @TestBean}), que lança a mesma
 * {@code DuplicateSkuException}. O {@link SkuIndexInitializer} vira um mock: {@code @SpringBootTest} executa os
 * {@code ApplicationRunner}, e o de verdade tentaria conectar no banco. Todas as subclasses compartilham a configuração,
 * então o Spring reaproveita UM contexto.
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class AbstractApplicationTest {

    protected static final String KEY = "lkd-demo-key";
    protected static final String MISSING_ID = "000000000000000000000000";
    protected static final String TYPE = "https://tools.ietf.org/html/rfc9110#section-";

    @TestBean(name = "mongoProductRepository", methodName = "inMemoryProductRepository")
    protected ProductRepository mongoProductRepository;

    @MockitoBean
    protected SkuIndexInitializer skuIndexInitializer;

    @Autowired
    protected MockMvc mvc;

    static ProductRepository inMemoryProductRepository() {
        return new InMemoryProductRepository();
    }

    @BeforeEach
    void clearRepository() {
        repository().clear();
    }

    protected InMemoryProductRepository repository() {
        return (InMemoryProductRepository) mongoProductRepository;
    }

    protected ResultActions postProduct(String body) throws Exception {
        return mvc.perform(json(post("/api/products"), body));
    }

    protected ResultActions putProduct(String id, String body) throws Exception {
        return mvc.perform(json(put("/api/products/{id}", id), body));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.header("X-Api-Key", KEY).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    protected String createProduct(String sku) throws Exception {
        String created = postProduct(product(sku))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(created, "$.id");
    }

    protected static String product(String sku) {
        return "{\"name\":\"Teclado\",\"sku\":\"" + sku + "\",\"price\":199.90,\"stock\":10}";
    }

    /** O que TODO erro tem de ter, venha de onde vier. */
    protected static void expectProblem(ResultActions result, int status, String section, String title, String instance)
            throws Exception {
        String correlationId = result.andReturn().getResponse().getHeader("X-Correlation-Id");
        result.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(jsonPath("$.type").value(TYPE + section))
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.instance").value(instance))
                .andExpect(jsonPath("$.correlationId").value(correlationId));
    }
}
