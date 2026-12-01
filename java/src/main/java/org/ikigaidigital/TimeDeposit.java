package org.ikigaidigital;

/**
 * Legacy shared model, kept unchanged for existing callers.
 *
 * @deprecated The API uses {@link Deposit}, which owns the accrual schedule and a {@code long} id.
 *             Kept source- and binary-compatible; scheduled for removal in a future breaking release.
 */
@Deprecated
public class TimeDeposit {
    private int id;
    private String planType;
    private Double balance;
    private int days;

    public TimeDeposit(int id, String planType, Double balance, int days) {
        this.id = id;
        this.planType = planType;
        this.balance = balance;
        this.days = days;
    }

    public int getId() { return id; }

    public String getPlanType() {
        return planType;
    }

    public Double getBalance() {
        return balance;
    }

    public int getDays() {
        return days;
    }

    public void setBalance(Double balance) {
        this.balance = balance;
    }
}
