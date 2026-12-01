package org.ikigaidigital.timedeposit.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class InterestCalculatorTest {

    private final InterestCalculator calculator = InterestCalculator.withDefaultPolicies();

    @ParameterizedTest(name = "{0} at {1} days: {2} -> {3}")
    @CsvSource({
            "BASIC,    30, 1000.00, 1000.00",
            "BASIC,    31, 1000.00, 1000.83",
            "STUDENT, 365, 1000.00, 1002.50",
            "STUDENT, 366, 1000.00, 1000.00",
            "PREMIUM,  45, 1000.00, 1000.00",
            "PREMIUM,  46, 1000.00, 1004.17"
    })
    void appliesOneMonthlyCycle(PlanType plan, int days, String balance, String expected) {
        assertThat(calculator.nextBalance(plan, new BigDecimal(balance), days)).isEqualByComparingTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"BASIC, 1234567.00, 45", "STUDENT, 99999.99, 200", "PREMIUM, 5.99, 100"})
    void decimalAndLegacyDoubleEntryPointsAgree(PlanType plan, String balance, int days) {
        double legacy = calculator.nextBalance(Optional.of(plan), new BigDecimal(balance).doubleValue(), days);

        assertThat(calculator.nextBalance(plan, new BigDecimal(balance), days))
                .isEqualByComparingTo(BigDecimal.valueOf(legacy).setScale(2, java.math.RoundingMode.HALF_UP));
    }
}
