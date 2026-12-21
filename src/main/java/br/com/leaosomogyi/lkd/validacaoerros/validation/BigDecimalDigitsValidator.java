package br.com.leaosomogyi.lkd.validacaoerros.validation;

import java.math.BigDecimal;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.constraints.Digits;

/**
 * {@code @Digits} para {@link BigDecimal} que ignora zeros à direita: {@code 199.900} vale tanto quanto {@code 199.90}.
 * <p>
 * Por que existe: o validador do Hibernate Validator ({@code DigitsValidatorForNumber}) só remove os zeros à direita dos
 * OUTROS tipos numéricos. Num {@code BigDecimal} ele conta a escala como veio no JSON, e {@code 10.500} seria recusado por
 * "3 casas decimais". O contrato da série diz que esse valor passa.
 * <p>
 * O ponto forte do Bean Validation aqui: dá para trocar o VALIDADOR sem trocar a ANOTAÇÃO. Esta classe é declarada em
 * {@code META-INF/services/jakarta.validation.ConstraintValidator}; o Hibernate Validator a soma aos validadores que já
 * tem, e o tipo mais específico ({@code BigDecimal} em vez de {@code Number}) vence. O DTO continua com o {@code @Digits}
 * padrão. No .NET não há {@code @Digits}, e o repo irmão escreve o atributo inteiro ({@code [DecimalDigits(6, 2)]}).
 */
public class BigDecimalDigitsValidator implements ConstraintValidator<Digits, BigDecimal> {

    private int maxInteger;
    private int maxFraction;

    @Override
    public void initialize(Digits digits) {
        this.maxInteger = digits.integer();
        this.maxFraction = digits.fraction();
    }

    @Override
    public boolean isValid(BigDecimal value, ConstraintValidatorContext context) {
        if (value == null) {
            return true; // convenção do Bean Validation: null é assunto do @NotNull
        }
        BigDecimal stripped = value.stripTrailingZeros();
        int integerDigits = stripped.precision() - stripped.scale();
        int fractionDigits = Math.max(stripped.scale(), 0);
        return integerDigits <= maxInteger && fractionDigits <= maxFraction;
    }
}
