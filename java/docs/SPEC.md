# XA Bank Time Deposit — Specification

**Status:** target design · Java 17 · Spring Boot 3 · Spring JDBC · PostgreSQL · Flyway · Testcontainers
**Planning scenario:** 1B+ deposits (estimates, not tested capacity).

## 1. Scope

- Exactly two routes: `GET /api/v1/time-deposits`, `POST /api/v1/time-deposits/interest-accruals`.
- `TimeDeposit` and `TimeDepositCalculator.updateBalance(List<TimeDeposit>)`: unchanged API and results, still in `org.ikigaidigital`; marked `@Deprecated` (refactoring in progress, removal only in a breaking release).
- Contract-first OpenAPI: `src/main/resources/static/openapi.yaml` → generated interfaces; Swagger UI served by springdoc.

## 2. Interest rules (current calculator is the oracle)

| Plan | Eligible when | Annual rate |
|---|---|---:|
| `basic` | `days > 30` | 1% |
| `student` | `30 < days < 366` | 3% |
| `premium` | `days > 45` | 5% |

- One call = one monthly increment: `balance * rate / 12` (same `double` order of operations), rounded `HALF_UP` to 2 decimals.
- Unknown plan: no interest.
- Calculator delegates to one `InterestPolicy` per `PlanType`. A new rule means a new policy class.

## 3. Accrual schedule

Each deposit carries its own schedule. No portfolio-wide runs, leases or high-water marks: each request claims due rows; the caller repeats.

| Column | Meaning |
|---|---|
| `opened_on` | Contractual opening date; age day 0 |
| `last_accrual_on` | Due date of the last applied cycle ("interest accrued through"); `NULL` before the first |
| `next_accrual_on` | Due date of the next cycle; `NULL` = never earns again |

- Next due date: first anniversary of `opened_on` after `last_accrual_on`, always from the opening date (Jan 31 → Feb 28 → Mar 31; no drift).
- Age used: `days = DAYS.between(opened_on, next_accrual_on)`, the due date, not the processing date. Late runs give the same result.
- After each cycle: `last_accrual_on` = its due date; next due date recomputed; `NULL` when the plan can never pay again (student after its last eligible cycle).
- Catch-up: `Deposit.accrueInterest(asOf, …)` applies **every** cycle due on or before `asOf` in one call, compounding monthly. A long delay is recovered in one batch.
- Naming: `next_accrual_on`. `_on` = `DATE` (as in `opened_on`); "accrual" is distinct from withdrawal debits, which also change the balance.

Assumption: eligibility is checked only at due dates and each cycle pays a full month (no proration), so the 30/45/366-day thresholds act at cycle granularity.

Example: premium opened `2026-11-15`.

| Due | Days | Interest |
|---|---:|---|
| 2026-12-15 | 30 | no |
| 2027-01-15 | 61 | yes |

The caller runs periodically (daily to start), pins one `asOf` per drain and repeats the POST until `hasMore` is false. Later runs pick up rows that become due afterwards.

## 4. API

### `GET /api/v1/time-deposits`

| Param | Default | Bounds |
|---|---|---|
| `page` | `0` | `page * size <= 10 000` |
| `size` | `20` | `1..100` |
| `sort` | `id,asc` | `id` or `days`; `asc`/`desc`; `id` tie-breaker |
| `planType` | — | `basic`, `student`, `premium` |
| `minDays` | — | `>= 0` |
| `withdrawalLimit` | `50` | `0..50` |

```json
{
  "content": [
    { "id": 42, "planType": "premium", "balance": 1050.00, "days": 60,
      "withdrawals": [ { "id": 7, "amount": 25.00, "date": "2026-11-15" } ] }
  ],
  "page": 0, "size": 20, "hasNext": true, "hasPrevious": false
}
```

- `days = DAYS.between(opened_on, today)`, using an injected `Clock` in the business time zone.
- `size + 1` rows fetched to compute `hasNext`; no `COUNT(*)`.
- `sort=days` maps to inverse `opened_on`; `minDays` maps to `opened_on <= today - minDays`.
- Withdrawals: the latest N per deposit, one query for the page IDs (`LATERAL … ORDER BY date DESC, id DESC LIMIT N`). Skipped when `withdrawalLimit=0`.
- Allow-listed sort and filters only; values bound as parameters.

### `POST /api/v1/time-deposits/interest-accruals`

- POST: each call processes one bounded batch (a command). `200`, not `201`: no route exposes the created accruals.
- Draining = repeating the POST with the same `asOf`; no single request touches the whole portfolio.

```json
// request (optional body)
{ "asOf": "2026-12-01", "limit": 1000 }
// response 200
{ "asOf": "2026-12-01", "processed": 1000, "updated": 870, "hasMore": true }
```

- `asOf`: inclusive cut-off ("everything due on or before"). It has no start, so it is not `from`. Defaults to today; `asOf > today` → `400`.
- One call processes one batch: optional `limit` (1–5000), default `time-deposit.accrual.batch-size` (1000). The caller lowers or raises it with database pressure.
- `processed`: due deposits evaluated (including zero-interest ones); `updated`: balance changed.
- `hasMore`: some deposit is still due on or before `asOf`, possibly locked by another caller. `processed: 0, hasMore: true` → back off with jitter.
- A cycle is never credited twice. If the response is lost after commit, a retry processes the next batch; counters are not stored.
- Nothing due → no-op (`processed: 0, hasMore: false`).

Claim, calculation and writes form one `READ COMMITTED` transaction:

```sql
SELECT id, plan_type, opened_on, balance, last_accrual_on, next_accrual_on
FROM time_deposits
WHERE next_accrual_on <= :asOf
ORDER BY next_accrual_on, id
LIMIT :batchSize
FOR UPDATE SKIP LOCKED;

-- deposits.forEach(d -> d.accrueInterest(asOf, calculator, schedule))

UPDATE time_deposits
SET balance = :balance, last_accrual_on = :last, next_accrual_on = :next
WHERE id = :id;  -- rows are locked by the SELECT above
```

| Situation | Outcome |
|---|---|
| Concurrent calls | Disjoint rows; a caller may get `processed: 0, hasMore: true` |
| Row advanced by another caller | Skipped (no longer due) |
| Pod dies before commit | Rollback; rows stay due |
| Response lost after commit | Cycles stay applied; retry takes the next batch |
| Caller stops for months | Rows stay due; every missed cycle applied in the next call |
| New or backdated deposit | Picked up by a later call once due |

**Domain model:** `Deposit` (id, `PlanType`, opening date, balance, schedule) owns the accrual rule and calls `InterestCalculator`. The legacy `TimeDepositCalculator` is now an adapter over the same `InterestCalculator` (String plan → `PlanType`), so both paths give identical balances (the original `double` arithmetic). New code never depends on the legacy classes (ArchUnit).

## 5. Schema (Flyway)

```sql
CREATE TABLE time_deposits (
    id               BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    plan_type        VARCHAR(16)    NOT NULL CHECK (plan_type IN ('basic','student','premium')),
    opened_on        DATE           NOT NULL,
    balance          NUMERIC(19,2)  NOT NULL,
    last_accrual_on  DATE,
    next_accrual_on  DATE
);
CREATE INDEX time_deposits_due_idx    ON time_deposits (next_accrual_on, id) WHERE next_accrual_on IS NOT NULL;
CREATE INDEX time_deposits_opened_idx ON time_deposits (opened_on, id);

CREATE TABLE withdrawals (
    id               BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    time_deposit_id  BIGINT         NOT NULL REFERENCES time_deposits(id),
    amount           NUMERIC(19,2)  NOT NULL,
    date             DATE           NOT NULL
);
CREATE INDEX withdrawals_latest_idx ON withdrawals (time_deposit_id, date DESC, id DESC);
```

- snake_case names (README's `timeDeposits`/`planType` are logical names).
- `BIGINT` ids: `INTEGER` tops out at 2.1B, which is too close for 1B deposits and too small for withdrawals. README's "Integer" is read as a logical integer.
- Withdrawals are seeded by tests; this service does not create them.

## 6. Packages

```text
org.ikigaidigital
├── TimeDeposit.java                  # legacy model, unchanged, @Deprecated
├── TimeDepositCalculator.java        # legacy facade: adapter over InterestCalculator, @Deprecated
└── timedeposit
    ├── TimeDepositApplication.java       # Spring Boot entry point
    ├── config                            # bean wiring (ApplicationConfiguration), web converters
    ├── domain                            # plain Java, no Spring
    │   ├── Deposit.java                  # entity: accrueInterest(asOf, …) applies all due cycles
    │   ├── InterestCalculator.java       # monthly rule shared by Deposit and the legacy facade
    │   ├── PlanType.java
    │   ├── InterestPolicy.java           # BasicPolicy, StudentPolicy, PremiumPolicy, InterestPolicyRegistry
    │   └── AccrualSchedule.java          # due date, age at cycle, next date or none
    ├── application
    │   ├── ListTimeDeposits.java         # use case
    │   ├── AccrueDueInterest.java        # use case
    │   ├── TimeDepositRepository.java    # outbound port
    │   └── *View / *Query / *Result      # records
    └── adapter
        ├── web                           # controller (implements generated API), error mapping
        └── persistence                   # JdbcTimeDepositRepository (JdbcClient, explicit SQL)
```

- Dependencies point inward only: `adapter → application → domain`; `config` is the composition root. Enforced by ArchUnit.
- No inbound-port interfaces: the controller calls use-case classes directly. The only port is outbound (repository).
- `PlanType` ↔ `"basic"` mapping lives in the adapters; no Jackson or JDBC annotations in `domain`.

## 7. Flow

### List Time Deposits

```mermaid
sequenceDiagram
    participant Client as API client
    participant API as TimeDepositController
    participant UC as ListTimeDeposits
    participant Clock as Business clock
    participant Repo as JdbcTimeDepositRepository
    participant DB as PostgreSQL
    Client->>API: GET /api/v1/time-deposits with page and filters
    API->>API: Build validated DepositQuery
    API->>UC: list(query)
    UC->>Clock: Read today's business date
    Clock-->>UC: today
    UC->>Repo: findPage(query, today)
    Repo->>DB: SELECT deposits with filters, sort, LIMIT size plus one and OFFSET
    Note over Repo,DB: One extra row determines hasNext, no total count query
    DB-->>Repo: Ordered deposit rows
    Repo->>Repo: Compute days and trim the extra row
    opt Page has IDs and withdrawalLimit is greater than zero
        Repo->>DB: SELECT latest withdrawals for page IDs using LATERAL limit
        DB-->>Repo: Withdrawal rows ordered by date and ID
    end
    Repo-->>UC: DepositPage(content, hasNext)
    UC-->>API: DepositSlice(page, size, hasPrevious)
    API->>API: Map application views to response DTOs
    API-->>Client: 200 OK with content and page metadata
```

### Accrue Due Interest

```mermaid
sequenceDiagram
    participant Job as Accrual caller
    participant API as TimeDepositController
    participant UC as AccrueDueInterest
    participant Repo as JdbcTimeDepositRepository
    participant Deposit as Deposit entity
    participant Calc as InterestCalculator
    participant Schedule as AccrualSchedule
    participant DB as PostgreSQL
    loop while hasMore
        Job->>API: POST /api/v1/time-deposits/interest-accruals with asOf
        API->>UC: accrue(asOf, limit)
        UC->>Repo: lockDue(asOf, limit)
        Repo->>DB: SELECT due rows FOR UPDATE SKIP LOCKED
        DB-->>Repo: Locked rows
        Repo-->>UC: Locked Deposit batch
        UC->>Deposit: accrueInterest(asOf, calculator, schedule)
        Note over Deposit,Schedule: Apply each cycle due by asOf. Calculate at each due date and advance the schedule.
        Deposit->>Calc: nextBalance(planType, balance, days)
        Calc-->>Deposit: New balance
        Deposit->>Schedule: nextDueDate(planType, openedOn, lastAccrualOn)
        Schedule-->>Deposit: Next due date or empty
        Deposit-->>UC: Whether the balance changed
        UC->>Repo: save(deposits)
        Repo->>DB: UPDATE balance and accrual dates
        UC->>Repo: anyDue(asOf)
        Repo->>DB: SELECT EXISTS for due rows
        DB-->>Repo: Whether rows remain due
        Repo-->>UC: hasMore
        Note over UC,DB: One transaction, committed before the HTTP response
        UC-->>API: AccrualResult(asOf, processed, updated, hasMore)
        API-->>Job: 200 OK with accrual result
        opt processed is 0 and hasMore is true
            Job->>Job: Back off with jitter
        end
    end
```

`hasMore: false` ends this drain, not future runs.

## 8. Scale (1B deposits)

- Anniversary due dates spread the load: ≈ 33M rows/day, ≈ 385 rows/s on average, ≈ 33k batches/day.
- Only due rows are read (partial index); `NULL` rows are never visited.
- Each batch is one short transaction holding at most 1000 row locks.
- Month-end clamping concentrates cohorts (Feb 28 collects days 28–31); actual peaks depend on opening dates.
- Updating indexed `next_accrual_on` prevents HOT and churns the index; tune autovacuum from measured churn.
- GET: the offset cap bounds deep-page cost; `sort=balance` is excluded because indexing `balance` would add index writes to every accrual.
- Details: [SCALABILITY.md](./SCALABILITY.md).

## 9. Tests

- **Characterization:** thresholds 30/31, 45/46, 365/366; rounding; unknown plan; in-place mutation; bit-for-bit comparison with a verbatim copy of the original calculator.
- **Unit:** each policy; `AccrualSchedule` (month-end anchor, student → `NULL`); `Deposit` (multi-cycle catch-up equals one cycle per call).
- **Testcontainers (PostgreSQL):** migrations; GET defaults, bounds, `hasNext`, sorts, filters, `withdrawalLimit` 0 and 50; POST with concurrent callers (each cycle applied once, multi-month catch-up in one call, back-off on `processed: 0`), catch-up, student expiry, `asOf > today` → `400`; Swagger serves the contract.
- **ArchUnit:** layer dependencies; `domain` free of Spring.

## 10. Trade-offs not implemented

| Topic | Kata choice | Production path |
|---|---|---|
| Accrual calendar | Per-deposit anniversary (spreads load) | Confirm with business; calendar month-end is the same model with one shared due date, but bursty |
| Monthly granularity | Age checked only at cycle dates; 30/45-day rules collapse (cycle 1 has 28–31 days, cycle 2 has 59–62); cycle 12 depends on leap years; no proration | Daily accrual with monthly capitalization |
| Balance as of due date | Interest uses the balance at processing time; a withdrawal between the due date and processing reduces it | Ledger with balance by date |
| Interest ledger | None; only the balance changes | `accrual_entries(deposit_id, cycle)` unique: audit, monthly totals, DB-level exactly-once |
| Per-call result | Not stored; each call reports only its own batch | Metrics: due backlog, throughput, lag |
| Caller | Periodic CronJob draining over HTTP | Worker deployment calling the use case directly |
| Due-row index churn | Partial index on `next_accrual_on` | Separate schedule table only if measurements justify it |
| Partitioning | None | Only for a measured index/vacuum bottleneck; adds no write capacity |
| Closed or matured deposits | Not modelled (only student expiry → `NULL`) | `status` / maturity; `NULL` schedule on close |
| Backdated imports | Catch-up applies every missed cycle at today's balance | Explicit backfill policy |
| GET scope | Global listing | Authenticated customer scope; index the real access path |
| Deep pagination | Offset capped at 10 000 | Keyset (`after` cursor) |
| `sort=balance` | Removed | Only inside customer scope (small sets) |
| Filter/sort indexes | `(opened_on, id)` only | Add from measured query plans; `statement_timeout` |
| Read replicas | None | Replicas for GET; read-after-write goes to the primary; expect lag during accrual peaks |
| Withdrawal ingestion | Test fixtures only | Idempotent Core Banking events; debit under the same row lock |
| Money in `TimeDeposit` | `Double` at the legacy boundary; not exact for all cents | `BigDecimal` in a breaking release |
| Validation and errors | Minimal `400`s (README: not required) | Problem Details, full constraint coverage |
| Capacity | Estimates only | Load tests with realistic due-date distributions; no linear extrapolation |
