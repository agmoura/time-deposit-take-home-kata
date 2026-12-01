package org.ikigaidigital.timedeposit.application;

import java.time.LocalDate;

public record AccrualResult(LocalDate asOf, int processed, int updated, boolean hasMore) {
}
