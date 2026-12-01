package org.ikigaidigital.timedeposit.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class InterestPolicyRegistryTest {

    @Test
    void resolvesPoliciesByPlanType() {
        InterestPolicyRegistry policies = InterestPolicyRegistry.defaults();

        assertThat(policies.forPlan(PlanType.BASIC)).containsInstanceOf(BasicPolicy.class);
        assertThat(policies.forPlan(PlanType.STUDENT)).containsInstanceOf(StudentPolicy.class);
        assertThat(policies.forPlan(PlanType.PREMIUM)).containsInstanceOf(PremiumPolicy.class);
    }

    @Test
    void aPlanWithoutAPolicyEarnsNothing() {
        InterestCalculator calculator = new InterestCalculator(new InterestPolicyRegistry(List.of(new BasicPolicy())));

        assertThat(calculator.nextBalance(PlanType.PREMIUM, new java.math.BigDecimal("1000.00"), 100))
                .isEqualByComparingTo("1000.00");
    }

    @Test
    void rejectsTwoPoliciesForTheSamePlan() {
        assertThatThrownBy(() -> new InterestPolicyRegistry(List.of(new BasicPolicy(), new BasicPolicy())))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
