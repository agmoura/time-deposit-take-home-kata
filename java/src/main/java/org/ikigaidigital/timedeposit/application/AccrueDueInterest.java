package org.ikigaidigital.timedeposit.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.ikigaidigital.timedeposit.domain.AccrualSchedule;
import org.ikigaidigital.timedeposit.domain.Deposit;
import org.ikigaidigital.timedeposit.domain.InterestCalculator;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case: bring a batch of due deposits up to date, in one transaction.
 * Concurrent callers take disjoint rows ({@code SKIP LOCKED}); a crash rolls back only this batch.
 */
public class AccrueDueInterest {

    /** Upper bound for a caller-supplied limit: bounds row locks and transaction time. */
    public static final int MAX_BATCH_SIZE = 5_000;

    private final TimeDepositRepository repository;
    private final InterestCalculator calculator;
    private final AccrualSchedule schedule;
    private final Clock clock;
    private final int batchSize;

    public AccrueDueInterest(TimeDepositRepository repository, InterestCalculator calculator,
                             AccrualSchedule schedule, Clock clock, int batchSize) {
        this.repository = repository;
        this.calculator = calculator;
        this.schedule = schedule;
        this.clock = clock;
        this.batchSize = batchSize;
    }

    @Transactional
    public AccrualResult accrue(LocalDate requestedAsOf, Integer requestedLimit) {
        int limit = requestedLimit != null ? requestedLimit : batchSize;
        if (limit < 1 || limit > MAX_BATCH_SIZE)
            throw new InvalidRequestException("limit must be between 1 and " + MAX_BATCH_SIZE);

        LocalDate today = LocalDate.now(clock);
        LocalDate asOf = requestedAsOf != null ? requestedAsOf : today;

        if (asOf.isAfter(today))
            throw new InvalidRequestException("asOf must not be after " + today);

        List<Deposit> deposits = repository.lockDue(asOf, limit);

        int updated = (int) deposits.stream()
            .filter(deposit -> deposit.accrueInterest(asOf, calculator, schedule))
            .count();
            
        repository.save(deposits);

        return new AccrualResult(asOf, deposits.size(), updated, repository.anyDue(asOf));
    }
}
