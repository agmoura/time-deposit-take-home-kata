package org.ikigaidigital;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Characterization of the legacy calculator. Every expected balance is a literal recorded from the original
 * implementation (commit c4ea358); exact {@code double} equality proves the refactor changed no result.
 */
@SuppressWarnings("deprecation") // exercises the legacy API on purpose
class TimeDepositCalculatorTest {

    private final TimeDepositCalculator calculator = new TimeDepositCalculator();

    @Test
    void updateBalance_Test() {
        List<TimeDeposit> plans = Arrays.asList(new TimeDeposit(1, "basic", 1234567.00, 45));

        calculator.updateBalance(plans);

        assertThat(plans.get(0).getBalance()).isEqualTo(1235595.81);
    }

    @ParameterizedTest(name = "{0} at {1} days: {2} -> {3}")
    @CsvSource({
            "basic,     30, 1000.0, 1000.0",
            "basic,     31, 1000.0, 1000.83",
            "student,   31, 1000.0, 1002.5",
            "student,  365, 1000.0, 1002.5",
            "student,  366, 1000.0, 1000.0",
            "premium,   45, 1000.0, 1000.0",
            "premium,   46, 1000.0, 1004.17",
            "gold,     100, 1000.0, 1000.0",
            "Basic,    100, 1000.0, 1000.0",
            "basic,    100,    6.0,    6.01",
            "basic,    100,   5.99,    5.99"
    })
    void thresholdsRoundingAndUnknownPlans(String plan, int days, double balance, double expected) {
        List<TimeDeposit> deposits = List.of(new TimeDeposit(1, plan, balance, days));

        calculator.updateBalance(deposits);

        assertThat(deposits.get(0).getBalance()).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} at {1} days: {2} -> {3}")
    @CsvFileSource(resources = "/characterization/original-calculator-results.csv", numLinesToSkip = 1)
    void matchesResultsRecordedFromTheOriginalImplementation(String plan, int days, double balance, double expected) {
        List<TimeDeposit> deposits = List.of(new TimeDeposit(1, plan, balance, days));

        calculator.updateBalance(deposits);

        assertThat(deposits.get(0).getBalance()).isEqualTo(expected);
    }

    @Test
    void mutatesTheGivenInstancesInPlaceAndKeepsOtherFields() {
        TimeDeposit deposit = new TimeDeposit(7, "premium", 2000.0, 60);

        calculator.updateBalance(List.of(deposit));

        assertThat(deposit.getBalance()).isEqualTo(2008.33);
        assertThat(deposit.getId()).isEqualTo(7);
        assertThat(deposit.getPlanType()).isEqualTo("premium");
        assertThat(deposit.getDays()).isEqualTo(60);
    }
}
