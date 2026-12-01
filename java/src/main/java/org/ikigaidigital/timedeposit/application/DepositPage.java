package org.ikigaidigital.timedeposit.application;

import java.util.List;

public record DepositPage(List<DepositView> content, boolean hasNext) {
}
