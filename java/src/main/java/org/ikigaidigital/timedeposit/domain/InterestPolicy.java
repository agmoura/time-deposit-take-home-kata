package org.ikigaidigital.timedeposit.domain;

/** Plan-specific interest rule. Add a plan by adding an implementation; the calculator stays closed. */
public interface InterestPolicy {

    PlanType planType();

    double annualRate();

    /** Plan-specific eligibility, checked after the shared 30-day grace period. */
    boolean isEligible(int days);

    /**
     * False once the plan can never pay again at this age or later. Lets the accrual schedule stop
     * visiting a deposit; must imply {@code isEligible(d) == false} for every {@code d >= days}.
     */
    default boolean canEarnAtOrAfter(int days) {
        return true;
    }
}
