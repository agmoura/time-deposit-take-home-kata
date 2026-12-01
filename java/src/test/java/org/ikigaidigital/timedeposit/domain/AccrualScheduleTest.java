package org.ikigaidigital.timedeposit.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AccrualScheduleTest {

    private final AccrualSchedule schedule = new AccrualSchedule(InterestPolicyRegistry.defaults());

    @Test
    void dueDatesAreAnchoredOnTheOpeningDate() {
        LocalDate openedOn = LocalDate.of(2026, 1, 31);

        assertThat(AccrualSchedule.dueDateAfter(openedOn, null)).isEqualTo(LocalDate.of(2026, 2, 28));
        // MONTHS.between(Jan 31, Feb 28) is 0: the next anniversary must still be Mar 31, not Feb 28 again
        assertThat(AccrualSchedule.dueDateAfter(openedOn, LocalDate.of(2026, 2, 28))).isEqualTo(LocalDate.of(2026, 3, 31));
        assertThat(AccrualSchedule.dueDateAfter(openedOn, LocalDate.of(2026, 3, 31))).isEqualTo(LocalDate.of(2026, 4, 30));
    }

    @Test
    void ageCountsTheOpeningDateAsDayZero() {
        assertThat(AccrualSchedule.ageInDays(LocalDate.of(2026, 11, 15), LocalDate.of(2026, 12, 15))).isEqualTo(30);
        assertThat(AccrualSchedule.ageInDays(LocalDate.of(2026, 11, 15), LocalDate.of(2027, 1, 15))).isEqualTo(61);
    }

    @Test
    void basicAndPremiumAlwaysHaveANextDueDate() {
        LocalDate openedOn = LocalDate.of(2020, 1, 1);

        assertThat(schedule.nextDueDate(PlanType.BASIC, openedOn, LocalDate.of(2030, 1, 1))).contains(LocalDate.of(2030, 2, 1));
        assertThat(schedule.nextDueDate(PlanType.PREMIUM, openedOn, LocalDate.of(2030, 1, 1))).contains(LocalDate.of(2030, 2, 1));
    }

    @Test
    void studentStopsOnceItCanNeverEarnAgain() {
        LocalDate openedOn = LocalDate.of(2025, 11, 1);

        // after 2026-10-01, the next cycle is due 2026-11-01 at 365 days: still eligible
        assertThat(schedule.nextDueDate(PlanType.STUDENT, openedOn, LocalDate.of(2026, 10, 1))).contains(LocalDate.of(2026, 11, 1));
        // after 2026-11-01, the next cycle would be due 2026-12-01 at 395 days: never eligible again
        assertThat(schedule.nextDueDate(PlanType.STUDENT, openedOn, LocalDate.of(2026, 11, 1))).isEmpty();
    }

    @Test
    void plansWithoutPoliciesAreNeverScheduled() {
        AccrualSchedule withoutPolicies = new AccrualSchedule(new InterestPolicyRegistry(List.of()));

        assertThat(withoutPolicies.nextDueDate(PlanType.BASIC, LocalDate.of(2026, 1, 1), null)).isEmpty();
    }

    @Test
    void stoppingTheScheduleNeverDropsInterestTheCalculatorWouldPay() {
        for (InterestPolicy policy : java.util.List.of(new BasicPolicy(), new StudentPolicy(), new PremiumPolicy())) {
            for (int days = 0; days <= 2000; days++) {
                if (!policy.canEarnAtOrAfter(days)) {
                    for (int later = days; later <= 2000; later++) {
                        assertThat(policy.isEligible(later)).as("%s at %s", policy.planType(), later).isFalse();
                    }
                    break;
                }
            }
        }
    }
}
