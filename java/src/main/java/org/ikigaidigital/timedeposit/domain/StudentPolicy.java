package org.ikigaidigital.timedeposit.domain;

/** 3% a year; no interest after one year (the original calculator pays while {@code days < 366}). */
final class StudentPolicy implements InterestPolicy {

    static final int LAST_ELIGIBLE_DAY = 365;

    @Override
    public PlanType planType() {
        return PlanType.STUDENT;
    }

    @Override
    public double annualRate() {
        return 0.03;
    }

    @Override
    public boolean isEligible(int days) {
        return days <= LAST_ELIGIBLE_DAY;
    }

    @Override
    public boolean canEarnAtOrAfter(int days) {
        return days <= LAST_ELIGIBLE_DAY;
    }
}
