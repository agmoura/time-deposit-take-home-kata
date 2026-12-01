package org.ikigaidigital.timedeposit.application;

import org.ikigaidigital.timedeposit.domain.PlanType;

/**
 * GET criteria. {@code planType} and {@code minDays} are optional (null).
 * The offset cap bounds the rows the database walks for deep pages.
 */
public record DepositQuery(int page, int size, DepositSort sort, PlanType planType, Integer minDays, int withdrawalLimit) {

    public static final int MAX_SIZE = 100;
    public static final int MAX_OFFSET = 10_000;
    public static final int MAX_WITHDRAWALS = 50;

    public DepositQuery {
        require(page >= 0, "page must be >= 0");
        require(size >= 1 && size <= MAX_SIZE, "size must be between 1 and " + MAX_SIZE);
        require((long) page * size <= MAX_OFFSET, "page * size must not exceed " + MAX_OFFSET);
        require(sort != null, "sort is required");
        require(minDays == null || minDays >= 0, "minDays must be >= 0");
        require(withdrawalLimit >= 0 && withdrawalLimit <= MAX_WITHDRAWALS,
                "withdrawalLimit must be between 0 and " + MAX_WITHDRAWALS);
    }

    public long offset() {
        return (long) page * size;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new InvalidRequestException(message);
        }
    }
}
