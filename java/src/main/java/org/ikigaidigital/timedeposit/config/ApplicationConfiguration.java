package org.ikigaidigital.timedeposit.config;

import java.time.Clock;
import java.time.ZoneId;
import org.ikigaidigital.timedeposit.application.AccrueDueInterest;
import org.ikigaidigital.timedeposit.application.ListTimeDeposits;
import org.ikigaidigital.timedeposit.application.TimeDepositRepository;
import org.ikigaidigital.timedeposit.domain.AccrualSchedule;
import org.ikigaidigital.timedeposit.domain.InterestPolicyRegistry;
import org.ikigaidigital.timedeposit.domain.InterestCalculator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the framework-free domain and application classes. */
@Configuration(proxyBeanMethods = false)
class ApplicationConfiguration {

    /** Business dates (deposit age, accrual cut-off) are taken in this zone. */
    @Bean
    Clock clock(@Value("${time-deposit.business-zone}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }

    @Bean
    InterestPolicyRegistry interestPolicyRegistry() {
        return InterestPolicyRegistry.defaults();
    }

    @Bean
    InterestCalculator interestCalculator(InterestPolicyRegistry registry) {
        return new InterestCalculator(registry);
    }

    @Bean
    AccrualSchedule accrualSchedule(InterestPolicyRegistry registry) {
        return new AccrualSchedule(registry);
    }

    @Bean
    ListTimeDeposits listTimeDeposits(TimeDepositRepository repository, Clock clock) {
        return new ListTimeDeposits(repository, clock);
    }

    @Bean
    AccrueDueInterest accrueDueInterest(
        TimeDepositRepository repository,
        InterestCalculator calculator,
        AccrualSchedule schedule, Clock clock,
        @Value("${time-deposit.accrual.batch-size}") int batchSize) {
        return new AccrueDueInterest(repository, calculator, schedule, clock, batchSize);
    }
}
