package org.ikigaidigital.timedeposit.application;

import java.math.BigDecimal;
import java.util.List;
import org.ikigaidigital.timedeposit.domain.PlanType;

public record DepositView(long id, PlanType planType, BigDecimal balance, int days, List<WithdrawalView> withdrawals) {
}
