package br.com.leaosomogyi.lkd.validacaoerros.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import br.com.leaosomogyi.lkd.validacaoerros.dto.ProductRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

/**
 * As regras do {@link ProductRequest} sem Spring nenhum: prova que o {@link BigDecimalDigitsValidator} é achado pelo
 * {@code META-INF/services}, e não por algum bean.
 */
class BigDecimalDigitsValidatorTest {

    private static ValidatorFactory factory;

    @BeforeAll
    static void createFactory() {
        factory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void closeFactory() {
        factory.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {"10", "10.5", "199.90", "199.900", "10.5000000", "999999.99", "100000", "1E+5", "0.01"})
    void accepts(String price) {
        assertThat(violations(price)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.001", "10.501", "1000000", "1234567.891", "1E+6"})
    void rejects(String price) {
        assertThat(violations(price)).containsExactly("price must have at most 6 integer digits and 2 decimals");
    }

    private static List<String> violations(String price) {
        ProductRequest request = new ProductRequest("Teclado", "KB-001", new BigDecimal(price), 1);
        return factory.getValidator().validate(request).stream().map(ConstraintViolation::getMessage).toList();
    }
}
