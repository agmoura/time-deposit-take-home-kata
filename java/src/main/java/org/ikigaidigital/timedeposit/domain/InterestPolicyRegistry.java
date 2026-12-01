package org.ikigaidigital.timedeposit.domain;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Registry of one {@link InterestPolicy} per {@link PlanType}. */
public final class InterestPolicyRegistry {

    private final Map<PlanType, InterestPolicy> byPlan = new EnumMap<>(PlanType.class);

    public InterestPolicyRegistry(Collection<? extends InterestPolicy> policies) {
        for (InterestPolicy policy : policies) {
            if (byPlan.putIfAbsent(policy.planType(), policy) != null) {
                throw new IllegalArgumentException("Duplicate policy for " + policy.planType());
            }
        }
    }

    public static InterestPolicyRegistry defaults() {
        return new InterestPolicyRegistry(List.of(new BasicPolicy(), new StudentPolicy(), new PremiumPolicy()));
    }

    /** Policy for a supported plan. */
    public Optional<InterestPolicy> forPlan(PlanType planType) {
        return Optional.ofNullable(byPlan.get(planType));
    }
}
