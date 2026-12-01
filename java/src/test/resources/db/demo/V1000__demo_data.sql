-- Demo data for local runs only (test classpath). Dates are relative to the run date.
INSERT INTO time_deposits (plan_type, opened_on, balance, next_accrual_on)
SELECT plan, opened, balance, (opened + INTERVAL '1 month')::date
FROM (VALUES
    ('basic',   current_date - 10,  1000.00),
    ('basic',   current_date - 95,  25000.00),
    ('student', current_date - 40,  1500.00),
    ('student', current_date - 400, 800.00),
    ('premium', current_date - 40,  50000.00),
    ('premium', current_date - 75,  120000.00)
) AS seed(plan, opened, balance);

INSERT INTO withdrawals (time_deposit_id, amount, date)
SELECT id, 100.00, opened_on + 20 FROM time_deposits WHERE opened_on <= current_date - 20;
