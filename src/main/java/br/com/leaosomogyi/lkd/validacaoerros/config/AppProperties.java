package br.com.leaosomogyi.lkd.validacaoerros.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;

/**
 * Configuração da aplicação ({@code app.*}). As mesmas anotações do {@code ProductRequest} valem aqui: com
 * {@code @Validated}, chave em branco derruba o startup em vez de virar um 401 misterioso em produção.
 * <p>
 * Equivalente .NET: {@code AddOptions<AppOptions>().ValidateDataAnnotations().ValidateOnStart()}.
 *
 * @param apiKey chave exigida no header {@code X-Api-Key} (env {@code APP_API_KEY})
 */
@ConfigurationProperties("app")
@Validated
public record AppProperties(@NotBlank(message = "app.api-key is required") String apiKey) {
}
