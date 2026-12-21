package br.com.leaosomogyi.lkd.validacaoerros.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import br.com.leaosomogyi.lkd.validacaoerros.web.ApiKeyInterceptor;

/**
 * Registro do {@link ApiKeyInterceptor} em {@code /api/products/**} (ele mesmo decide: só POST/PUT/DELETE exigem a
 * chave). {@code /api/validation}, {@code /api/errors/**}, {@code /health}, {@code /swagger*} e {@code /openapi/**}
 * ficam livres.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AppProperties.class)
public class WebConfig implements WebMvcConfigurer {

    private final ApiKeyInterceptor apiKeyInterceptor;

    public WebConfig(ApiKeyInterceptor apiKeyInterceptor) {
        this.apiKeyInterceptor = apiKeyInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(apiKeyInterceptor).addPathPatterns("/api/products/**");
    }
}
