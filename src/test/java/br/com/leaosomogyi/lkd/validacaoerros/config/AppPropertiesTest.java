package br.com.leaosomogyi.lkd.validacaoerros.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Validação da configuração no startup: chave em branco e o app não sobe. No .NET: {@code ValidateOnStart()}. */
class AppPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PropertiesOnly.class);

    @Test
    void startsWithAKey() {
        runner.withPropertyValues("app.api-key=segredo").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(AppProperties.class).apiKey()).isEqualTo("segredo");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"app.api-key=", "outra.coisa=1"})
    void doesNotStartWithoutAKey(String property) {
        runner.withPropertyValues(property).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasRootCauseInstanceOf(BindValidationException.class)
                    .rootCause().hasMessageContaining("app.api-key is required");
        });
    }

    @EnableConfigurationProperties(AppProperties.class)
    static class PropertiesOnly {
    }
}
