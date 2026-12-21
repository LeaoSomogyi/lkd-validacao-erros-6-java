package br.com.leaosomogyi.lkd.validacaoerros.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import br.com.leaosomogyi.lkd.validacaoerros.controller.ProductController;

/**
 * O "antes": o mesmo controller só com o que o Spring entrega pronto (o equivalente ao handler que o Boot registra com
 * {@code spring.mvc.problemdetails.enabled=true}). O 400 sai certo, mas sem dizer QUAIS campos falharam. É a diferença
 * que o {@link ApiExceptionHandler} cobre à mão.
 */
class SpringDefaultProblemDetailTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ProductController(null))
            .setControllerAdvice(new OnlyWhatSpringProvides())
            .build();

    @Test
    void theDefault400DoesNotListTheFields() throws Exception {
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").value("Invalid request content."))
                .andExpect(jsonPath("$.errors").doesNotExist())
                // Desde o Spring Framework 7 o type ausente significa "about:blank" (RFC 9457) e não é escrito.
                .andExpect(jsonPath("$.type").doesNotExist());
    }

    @ControllerAdvice
    static class OnlyWhatSpringProvides extends ResponseEntityExceptionHandler {
    }
}
