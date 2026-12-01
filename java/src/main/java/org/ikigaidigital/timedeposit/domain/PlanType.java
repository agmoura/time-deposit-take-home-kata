package org.ikigaidigital.timedeposit.domain;

import java.util.Arrays;
import java.util.Optional;

/** Supported plans; {@link #code()} is the value used by the legacy model, the database and the API. */
public enum PlanType {
    BASIC("basic"),
    STUDENT("student"),
    PREMIUM("premium");

    private final String code;

    PlanType(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static Optional<PlanType> fromCode(String code) {
        return Arrays.stream(values()).filter(plan -> plan.code.equals(code)).findFirst();
    }
}
