package org.ikigaidigital.timedeposit.domain;

/** 5% a year; interest starts after 45 days (the original calculator pays when {@code days > 45}). */
final class PremiumPolicy implements InterestPolicy {

    static final int WAITING_DAYS = 45;

    @Override
    public PlanType planType() {
        return PlanType.PREMIUM;
    }

    @Override
    public double annualRate() {
        return 0.05;
    }

    @Override
    public boolean isEligible(int days) {
        return days > WAITING_DAYS;
    }
}
