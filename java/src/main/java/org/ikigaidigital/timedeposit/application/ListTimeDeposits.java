package org.ikigaidigital.timedeposit.application;

import java.time.Clock;
import java.time.LocalDate;
import org.springframework.transaction.annotation.Transactional;

/** Use case: read one slice of deposits with their latest withdrawals. */
public class ListTimeDeposits {

    private final TimeDepositRepository repository;
    private final Clock clock;

    public ListTimeDeposits(TimeDepositRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DepositSlice list(DepositQuery query) {
        DepositPage page = repository.findPage(query, LocalDate.now(clock));
        return new DepositSlice(page.content(), query.page(), query.size(), page.hasNext(), query.page() > 0);
    }
}
