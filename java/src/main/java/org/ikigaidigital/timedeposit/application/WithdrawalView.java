package org.ikigaidigital.timedeposit.application;

import java.math.BigDecimal;
import java.time.LocalDate;

public record WithdrawalView(long id, BigDecimal amount, LocalDate date) {
}
