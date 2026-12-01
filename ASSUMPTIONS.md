# Assumptions

Each line: what was unclear → what I assumed → why. Details and trade-offs: [SPEC](java/docs/SPEC.md).

## Interest

- **"1% / 3% / 5% interest" — per month or per year?** → Annual rates; one call applies `rate / 12`. → That is what the existing `updateBalance` computes, and it is the behaviour to preserve.
- **When is "monthly"?** → Each deposit's monthly anniversary of its opening date (`opened_on + n months`, clamped at month end, no drift). → Spreads the work across the month instead of one month-end burst at 1B deposits.
- **Day thresholds (30 / 45 / "1 year").** → Exactly as the existing code: interest when `days > 30`; premium when `days > 45`; student while `days < 366`. → The calculator is the oracle for behaviour.
- **Age at which a cycle is evaluated.** → Age at the cycle's due date, not at processing time. → Late processing gives the same result as on-time processing.
- **Partial months.** → No proration: a due cycle pays a full month or nothing. → Matches one `updateBalance` increment per call.
- **Missed cycles (job down for weeks).** → Every missed cycle is applied in the next call, compounding monthly on the current balance. → Resilient to long outages; withdrawals during the gap are not rebalanced (no balance-by-date ledger).
- **Student after one year.** → Its schedule ends (`next_accrual_on = NULL`); it is never visited again. → It can never earn again under the rules.
- **Unknown plan codes.** → No interest. → Existing behaviour.
- **Money precision.** → `NUMERIC(19,2)` in storage and API; the original `double` arithmetic is kept for the increment. → Identical results to the legacy calculator; exact cents for every `NUMERIC(19,2)` value would need a breaking change to `TimeDeposit`.

## API

- **"Update the balances of all time deposits" in one endpoint at 1B rows.** → `POST /interest-accruals` processes one bounded batch (default 1000, optional `limit` up to 5000); the job repeats while `hasMore`. → One request for 1B rows would time out and hold huge transactions.
- **POST vs PUT.** → POST: each call processes different deposits (a command). → PUT implies replacing state with the request body.
- **Cut-off date.** → `asOf`, default today, never in the future. → Deterministic drains; prevents accruing future cycles.
- **"Return all time deposits".** → Paginated slice (`page`, `size` ≤ 100, no total count), latest withdrawals per deposit (≤ 50). → Unbounded responses at 1B rows are not usable.
- **"Exactly two endpoints".** → Swagger UI and `/openapi.yaml` are documentation, not business endpoints.
- **Withdrawals.** → Created elsewhere (Core Banking); balances already include them. This service only reads them. → The kata asks for no withdrawal endpoint.

## Data and refactoring

- **`days` column.** → Not stored; derived from `opened_on`. → A stored counter needs a daily refresh and drifts.
- **Table names `timeDeposits`, `planType`.** → snake_case (`time_deposits`, `plan_type`). → PostgreSQL convention; the README names are logical.
- **"Integer" ids.** → `BIGINT`. → `INTEGER` tops out at 2.1B, too close for 1B+ deposits.
- **Opening date and first due date of new deposits.** → Supplied by whoever creates the deposit (`next_accrual_on = opened_on + 1 month`). → There is no create endpoint in scope.
- **Business time zone.** → One configured zone (UTC by default).
- **"No breaking changes to `TimeDeposit` / `updateBalance`".** → Same package, signature and results; marked `@Deprecated` and backed by the new `InterestCalculator`. → Legacy callers keep working while new code moves to the new model.
