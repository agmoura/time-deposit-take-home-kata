package org.ikigaidigital.timedeposit.application;

import java.util.Arrays;

/** Allow-listed sort orders; {@code id} is always the tie-breaker. */
public enum DepositSort {
    ID_ASC("id,asc"),
    ID_DESC("id,desc"),
    DAYS_ASC("days,asc"),
    DAYS_DESC("days,desc");

    private final String value;

    DepositSort(String value) {
        this.value = value;
    }

    public static DepositSort parse(String value) {
        return Arrays.stream(values())
                .filter(sort -> sort.value.equals(value))
                .findFirst()
                .orElseThrow(() -> new InvalidRequestException("Unsupported sort: " + value));
    }
}
