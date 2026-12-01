package org.ikigaidigital.timedeposit.application;

import java.time.LocalDate;
import java.util.List;
import org.ikigaidigital.timedeposit.domain.Deposit;

/** Outbound port for deposit storage. */
public interface TimeDepositRepository {

    /** Up to {@code query.size()} deposits plus whether another row exists after them. */
    DepositPage findPage(DepositQuery query, LocalDate today);

    /** Locks up to {@code limit} deposits due on or before {@code asOf}, skipping rows locked by others. */
    List<Deposit> lockDue(LocalDate asOf, int limit);

    /** Persists balance and schedule of deposits locked by {@link #lockDue}. */
    void save(List<Deposit> deposits);

    boolean anyDue(LocalDate asOf);
}
