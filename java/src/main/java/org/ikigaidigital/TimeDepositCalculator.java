package org.ikigaidigital;

import java.util.List;
import org.ikigaidigital.timedeposit.domain.InterestCalculator;
import org.ikigaidigital.timedeposit.domain.PlanType;

/**
 * Legacy entry point, kept source- and binary-compatible. It is now an adapter over
 * {@link InterestCalculator}: it maps the legacy {@code String} plan to {@link PlanType} and the
 * mutable {@link TimeDeposit} to the shared rule, so legacy and new callers get the same results.
 *
 * @deprecated New code uses {@link InterestCalculator} through
 *             {@link org.ikigaidigital.timedeposit.domain.Deposit}. Kept until a future breaking release.
 */
@Deprecated
public class TimeDepositCalculator {

    private final InterestCalculator interestCalculator;

    public TimeDepositCalculator() {
        this(InterestCalculator.withDefaultPolicies());
    }

    public TimeDepositCalculator(InterestCalculator interestCalculator) {
        this.interestCalculator = interestCalculator;
    }

    /** Applies one monthly increment to each deposit, in place. Signature and results unchanged. */
    public void updateBalance(List<TimeDeposit> xs) {
        for (TimeDeposit deposit : xs) {
            // Unknown plan codes map to empty and earn nothing, as before.
            double next = interestCalculator.nextBalance(PlanType.fromCode(deposit.getPlanType()), deposit.getBalance(), deposit.getDays());
            deposit.setBalance(next);
        }
    }
}
