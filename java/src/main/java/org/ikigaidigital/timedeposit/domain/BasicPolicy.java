package org.ikigaidigital.timedeposit.domain;

/** 1% a year, no plan-specific limit. */
final class BasicPolicy implements InterestPolicy {

    @Override
    public PlanType planType() {
        return PlanType.BASIC;
    }

    @Override
    public double annualRate() {
        return 0.01;
    }

    @Override
    public boolean isEligible(int days) {
        return true;
    }
}
