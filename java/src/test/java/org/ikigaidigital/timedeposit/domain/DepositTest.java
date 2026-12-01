package org.ikigaidigital.timedeposit.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DepositTest {

    private final InterestCalculator calculator = InterestCalculator.withDefaultPolicies();
    private final AccrualSchedule schedule = new AccrualSchedule(InterestPolicyRegistry.defaults());

    @Test
    void appliesEveryDueCycleCompoundingMonthly() {
        LocalDate openedOn = LocalDate.of(2026, 8, 1);
        Deposit deposit = new Deposit(1, PlanType.BASIC, openedOn, new BigDecimal("1000.00"), null, openedOn.plusMonths(1));

        boolean changed = deposit.accrueInterest(LocalDate.of(2026, 12, 1), calculator, schedule);

        assertThat(changed).isTrue();
        assertThat(deposit.balance()).isEqualByComparingTo("1003.33");
        assertThat(deposit.lastAccrualOn()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(deposit.nextAccrualOn()).isEqualTo(LocalDate.of(2027, 1, 1));
    }

    @Test
    void sameResultAsOneCyclePerCall() {
        LocalDate openedOn = LocalDate.of(2025, 1, 31);
        Deposit oneCall = new Deposit(1, PlanType.PREMIUM, openedOn, new BigDecimal("98765.43"), null, LocalDate.of(2025, 2, 28));
        Deposit stepByStep = new Deposit(2, PlanType.PREMIUM, openedOn, new BigDecimal("98765.43"), null, LocalDate.of(2025, 2, 28));

        oneCall.accrueInterest(LocalDate.of(2026, 1, 31), calculator, schedule);
        while (stepByStep.nextAccrualOn() != null && !stepByStep.nextAccrualOn().isAfter(LocalDate.of(2026, 1, 31))) {
            stepByStep.accrueInterest(stepByStep.nextAccrualOn(), calculator, schedule);
        }

        assertThat(oneCall.balance()).isEqualByComparingTo(stepByStep.balance());
        assertThat(oneCall.lastAccrualOn()).isEqualTo(stepByStep.lastAccrualOn());
        assertThat(oneCall.nextAccrualOn()).isEqualTo(LocalDate.of(2026, 2, 28));
    }

    @Test
    void advancesTheScheduleWithoutChangingTheBalanceWhenNoInterestIsDue() {
        LocalDate openedOn = LocalDate.of(2026, 10, 15);  // premium at 31 days: below 45
        Deposit deposit = new Deposit(1, PlanType.PREMIUM, openedOn, new BigDecimal("1000.00"), null, LocalDate.of(2026, 11, 15));

        assertThat(deposit.accrueInterest(LocalDate.of(2026, 12, 1), calculator, schedule)).isFalse();
        assertThat(deposit.lastAccrualOn()).isEqualTo(LocalDate.of(2026, 11, 15));
        assertThat(deposit.nextAccrualOn()).isEqualTo(LocalDate.of(2026, 12, 15));
    }

    @Test
    void doesNothingBeforeTheDueDate() {
        Deposit deposit = new Deposit(1, PlanType.BASIC, LocalDate.of(2026, 11, 20), new BigDecimal("1000.00"), null, LocalDate.of(2026, 12, 20));

        assertThat(deposit.accrueInterest(LocalDate.of(2026, 12, 1), calculator, schedule)).isFalse();
        assertThat(deposit.lastAccrualOn()).isNull();
    }
}
