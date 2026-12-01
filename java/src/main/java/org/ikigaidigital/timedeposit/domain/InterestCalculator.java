package org.ikigaidigital.timedeposit.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Monthly interest rule shared by the new {@link Deposit} and the legacy {@code TimeDepositCalculator}.
 *
 * <p>The arithmetic is the original one ({@code double}, increment rounded HALF_UP to cents), so both paths
 * produce identical balances while the refactoring is in progress.
 */
public class InterestCalculator {

    /** README: no interest is applied for the first 30 days, for every plan. */
    static final int GRACE_PERIOD_DAYS = 30;

    private final InterestPolicyRegistry policies;

    public InterestCalculator(InterestPolicyRegistry policies) {
        this.policies = policies;
    }

    public static InterestCalculator withDefaultPolicies() {
        return new InterestCalculator(InterestPolicyRegistry.defaults());
    }

    /** Balance after one monthly cycle at {@code days} of age; unchanged when no interest is due. */
    public double nextBalance(Optional<PlanType> planType, double balance, int days) {
        double interest = 0;
        if (days > GRACE_PERIOD_DAYS) {
            interest = planType.flatMap(policies::forPlan)
                    .filter(policy -> policy.isEligible(days))
                    .map(policy -> balance * policy.annualRate() / 12)
                    .orElse(0.0);
        }
        
        // Same arithmetic as the original: round the increment HALF_UP to cents, then add as double.
        return balance + new BigDecimal(interest).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /** Decimal entry point for the new model; rounds the result back to cents. */
    public BigDecimal nextBalance(PlanType planType, BigDecimal balance, int days) {
        double next = nextBalance(Optional.of(planType), balance.doubleValue(), days);
        return BigDecimal.valueOf(next).setScale(2, RoundingMode.HALF_UP);
    }
}
