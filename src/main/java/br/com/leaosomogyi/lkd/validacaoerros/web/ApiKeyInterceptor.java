package br.com.leaosomogyi.lkd.validacaoerros.web;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import br.com.leaosomogyi.lkd.validacaoerros.config.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * API Key ({@code X-Api-Key}) nas escritas de {@code /api/products/**} (POST/PUT/DELETE).
 * Registrado em {@link br.com.leaosomogyi.lkd.validacaoerros.config.WebConfig}.
 * <p>
 * Quem responde primeiro? O {@code preHandle} roda ANTES da leitura do corpo e do {@code @Valid}: sem chave e com corpo
 * inválido, a resposta é 401. No .NET a mesma ordem exige um authorization filter (um action filter perderia para o 400).
 * <p>
 * O 405 vem antes ainda: quando o método não existe na rota, o {@code HandlerMapping} falha e este interceptor nem roda.
 */
@Component
public class ApiKeyInterceptor implements HandlerInterceptor {

    public static final String HEADER = "X-Api-Key";

    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "DELETE");

    private final byte[] expectedKey;

    public ApiKeyInterceptor(AppProperties properties) {
        this.expectedKey = properties.apiKey().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!WRITE_METHODS.contains(request.getMethod())) {
            return true;
        }

        String provided = request.getHeader(HEADER);
        if (provided == null || provided.isBlank()) {
            throw new InvalidApiKeyException("Missing " + HEADER + " header.");
        }

        // Comparação em tempo constante (evita timing attack).
        if (!MessageDigest.isEqual(expectedKey, provided.getBytes(StandardCharsets.UTF_8))) {
            throw new InvalidApiKeyException("Invalid " + HEADER + " header.");
        }
        return true;
    }
}
