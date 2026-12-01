package org.ikigaidigital.timedeposit.application;

import java.util.List;

public record DepositSlice(List<DepositView> content, int page, int size, boolean hasNext, boolean hasPrevious) {
}
