package org.ikigaidigital.timedeposit.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A time deposit with its interest schedule. Unlike the legacy {@code TimeDeposit}, it owns the accrual rule:
 * every cycle due on or before a cut-off date is applied, so a long delay is caught up in one call.
 */
public final class Deposit {

    private final long id;
    private final PlanType planType;
    private final LocalDate openedOn;
    private BigDecimal balance;
    private LocalDate lastAccrualOn;
    private LocalDate nextAccrualOn;

    public Deposit(long id, PlanType planType, LocalDate openedOn, BigDecimal balance, LocalDate lastAccrualOn, LocalDate nextAccrualOn) {
        this.id = id;
        this.planType = planType;
        this.openedOn = openedOn;
        this.balance = balance;
        this.lastAccrualOn = lastAccrualOn;
        this.nextAccrualOn = nextAccrualOn;
    }

    /**
     * Applies every cycle due on or before {@code asOf}, compounding monthly. Age is taken at each due date,
     * so processing late gives the same result. Returns true when the balance changed.
     */
    public boolean accrueInterest(LocalDate asOf, InterestCalculator calculator, AccrualSchedule schedule) {
        BigDecimal before = balance;
        
        while (nextAccrualOn != null && !nextAccrualOn.isAfter(asOf)) {
            int days = AccrualSchedule.ageInDays(openedOn, nextAccrualOn);
            balance = calculator.nextBalance(planType, balance, days);
            lastAccrualOn = nextAccrualOn;
            nextAccrualOn = schedule.nextDueDate(planType, openedOn, lastAccrualOn).orElse(null);
        }

        return balance.compareTo(before) != 0;
    }

    public long id() {
        return id;
    }

    public PlanType planType() {
        return planType;
    }

    public LocalDate openedOn() {
        return openedOn;
    }

    public BigDecimal balance() {
        return balance;
    }

    public LocalDate lastAccrualOn() {
        return lastAccrualOn;
    }

    public LocalDate nextAccrualOn() {
        return nextAccrualOn;
    }
}
