package org.ikigaidigital.timedeposit.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * Per-deposit monthly schedule anchored on the opening date.
 * Assumption: "monthly" means the monthly anniversary of {@code openedOn}; this spreads the
 * portfolio's work across the month instead of a single month-end burst (see SPEC §3).
 */
public final class AccrualSchedule {

    private final InterestPolicyRegistry policies;

    public AccrualSchedule(InterestPolicyRegistry policies) {
        this.policies = policies;
    }

    /** Calendar days from the opening date (day 0) to {@code asOf}. */
    public static int ageInDays(LocalDate openedOn, LocalDate asOf) {
        return Math.toIntExact(ChronoUnit.DAYS.between(openedOn, asOf));
    }

    /**
     * First anniversary of {@code openedOn} after {@code lastAccrualOn} (or the first one when null).
     * Always computed from the anchor, so month-end clamping never drifts (Jan 31 → Feb 28 → Mar 31).
     */
    public static LocalDate dueDateAfter(LocalDate openedOn, LocalDate lastAccrualOn) {
        if (lastAccrualOn == null) {
            return openedOn.plusMonths(1);
        }
        
        // MONTHS.between(Jan 31, Feb 28) is 0, so step forward until the anniversary is past lastAccrualOn.
        long months = ChronoUnit.MONTHS.between(openedOn, lastAccrualOn) + 1;
        LocalDate due = openedOn.plusMonths(months);

        while (!due.isAfter(lastAccrualOn)) {
            due = openedOn.plusMonths(++months);
        }

        return due;
    }

    /** Next due date after {@code lastAccrualOn}; empty when the plan can never earn again. */
    public Optional<LocalDate> nextDueDate(PlanType planType, LocalDate openedOn, LocalDate lastAccrualOn) {
        LocalDate due = dueDateAfter(openedOn, lastAccrualOn);
        int age = ageInDays(openedOn, due);
        return policies.forPlan(planType)
                .filter(policy -> policy.canEarnAtOrAfter(age))
                .map(policy -> due);
    }
}
