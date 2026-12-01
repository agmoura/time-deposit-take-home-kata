package org.ikigaidigital.timedeposit.adapter.web;

import org.ikigaidigital.timedeposit.adapter.web.api.TimeDepositsApi;
import org.ikigaidigital.timedeposit.adapter.web.model.AccrualRequestDto;
import org.ikigaidigital.timedeposit.adapter.web.model.AccrualResultDto;
import org.ikigaidigital.timedeposit.adapter.web.model.DepositSliceDto;
import org.ikigaidigital.timedeposit.adapter.web.model.PlanTypeDto;
import org.ikigaidigital.timedeposit.adapter.web.model.TimeDepositDto;
import org.ikigaidigital.timedeposit.adapter.web.model.WithdrawalDto;
import org.ikigaidigital.timedeposit.application.AccrualResult;
import org.ikigaidigital.timedeposit.application.AccrueDueInterest;
import org.ikigaidigital.timedeposit.application.DepositQuery;
import org.ikigaidigital.timedeposit.application.DepositSlice;
import org.ikigaidigital.timedeposit.application.DepositSort;
import org.ikigaidigital.timedeposit.application.DepositView;
import org.ikigaidigital.timedeposit.application.ListTimeDeposits;
import org.ikigaidigital.timedeposit.domain.PlanType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** The two business routes; request/response types are generated from src/main/resources/static/openapi.yaml. */
@RestController
class TimeDepositController implements TimeDepositsApi {

    private final ListTimeDeposits listTimeDeposits;
    private final AccrueDueInterest accrueDueInterest;

    TimeDepositController(ListTimeDeposits listTimeDeposits, AccrueDueInterest accrueDueInterest) {
        this.listTimeDeposits = listTimeDeposits;
        this.accrueDueInterest = accrueDueInterest;
    }

    @Override
    public ResponseEntity<DepositSliceDto> listTimeDeposits(Integer page, Integer size, String sort, PlanTypeDto planType, Integer minDays, Integer withdrawalLimit) {
        DepositQuery query = new DepositQuery(page, size, DepositSort.parse(sort), toDomain(planType), minDays, withdrawalLimit);
        DepositSlice slice = listTimeDeposits.list(query);

        return ResponseEntity.ok(new DepositSliceDto(
            slice.content().stream().map(TimeDepositController::toDto).toList(),
            slice.page(),
            slice.size(),
            slice.hasNext(),
            slice.hasPrevious()
        ));
    }

    @Override
    public ResponseEntity<AccrualResultDto> accrueDueInterest(AccrualRequestDto request) {
        AccrualResult result = accrueDueInterest.accrue(
                request == null ? null : request.asOf(), request == null ? null : request.limit());
        
        return ResponseEntity.ok(new AccrualResultDto(result.asOf(), result.processed(), result.updated(), result.hasMore()));
    }

    private static PlanType toDomain(PlanTypeDto planType) {
        return planType == null ? null : PlanType.fromCode(planType.getValue()).orElseThrow();
    }

    private static TimeDepositDto toDto(DepositView view) {
        return new TimeDepositDto(
            view.id(),
            PlanTypeDto.fromValue(view.planType().code()),
            view.balance(),
            view.days(),
            view.withdrawals().stream().map(w -> new WithdrawalDto(w.id(), w.amount(), w.date())).toList()
        );
    }
}
