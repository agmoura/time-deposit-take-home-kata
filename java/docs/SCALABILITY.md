# Scalability Notes

Planning estimates for the [SPEC](./SPEC.md), not measured capacity. Validate with load tests and `EXPLAIN (ANALYZE, BUFFERS)`.

## Workload (1B deposits, uniform distribution assumed)

| Flow | Assumption | Load |
|---|---|---|
| GET | 20–30M daily users, 20–40% open deposits, 1.5–2 pages | 70–280 req/s average; 700–3,400 req/s peak |
| Accrual | One cycle per deposit every ~30 days | ≈ 33M rows/day (≈ 380 rows/s over 24 h) |
| Accrual in a 4 h window | Same volume | ≈ 2,300 rows/s ≈ 2.3 batches/s |
| Month-end | Feb 28 collects days 28–31 (≈ 4×) | ≈ 9,200 rows/s in 4 h; skew can be worse |

Required callers = target rows/s ÷ measured rows/s per caller. Catch-up cycles add to this.

## Accrual

- Each POST: ≤ 1000 rows, one transaction, `FOR UPDATE SKIP LOCKED`. Rollback scope = one batch.
- Drain: fixed `asOf`, repeat while `hasMore`; `processed: 0, hasMore: true` → back off with jitter. Run drains periodically.
- `SKIP LOCKED` splits rows, not capacity: no fairness, no linear scaling.
- Updating indexed `next_accrual_on` prevents HOT and churns the index head: watch dead tuples, index size, vacuum, WAL.
- Cap callers at the primary's measured capacity; do not autoscale them on HTTP or app CPU.
- Alert on the oldest due date and a growing backlog.

## GET

- `size + 1`, no `COUNT(*)`, offset ≤ 10,000. Max response: 100 deposits × 50 withdrawals.
- Sorts `id` / `days` only; no `balance` index on the primary (it would hit every accrual update).
- Production: authenticated customer scope, index `(customer_id, id)`.

## Read replicas — can only the replica be partitioned?

| | Physical replica | Logical subscriber / CDC store |
|---|---|---|
| Own partitions and indexes | **No** (byte copy of the primary) | **Yes** (PG 13+ can replicate into a partitioned table) |
| Lag | Low | Higher (≈ 1B updates/month to apply) |
| DDL, sequences | Replicated | Not replicated |
| Failover | Yes | No |

- Start with physical replicas for GET (`@Transactional(readOnly = true)` routed via `AbstractRoutingDataSource`); read-after-write → primary.
- Use a logical subscriber only when reads need a physical design the primary cannot afford (e.g. a `balance` index).

## Partitioning (primary)

Partition keys must be immutable and part of the PK/FKs. On one primary, partitioning adds no write capacity; it only shrinks indexes and vacuum units.

| Key | Verdict |
|---|---|
| Range `next_accrual_on` | Reject: every visit moves the row |
| Range `opened_on` | Reject: due query spans all partitions |
| Hash `id` / `customer_id` | Smaller indexes, parallel vacuum; customer pruning for GET. Due query still spans partitions |
| List on stored `anchor_day` (1–31) | Groups each day's cohort; needs partition-aware workers (global `asOf` query does not prune), composite keys, skew tests |

Partition only after measurements show an index or vacuum bottleneck. A separate schedule table still holds one row per active deposit.

## Pods and connection pools

Busy connections ≈ req/s × connection hold time. Keep the total across pods and callers under the database budget (≈ 2–4 × primary vCPUs), with headroom for admin and migrations.

| Item | Starting hypothesis (measure, then adjust) |
|---|---|
| GET | 3,400 req/s × 10 ms ≈ 34 busy connections |
| API pods | 3 minimum (HA); scale on p95 and CPU |
| Hikari per pod | 10–15, `connectionTimeout` ≈ 2 s |
| Accrual callers | 2–3 in a 4 h window; more only while rows/s improves |
| Pools | One shared pool today; a separate worker pool isolates load but not database capacity |

- Many pods: PgBouncer in transaction mode (prepared statements need 1.21+).
- Set statement and lock timeouts from measured latency.

## Escalation

1. Baseline and tune SQL, batch size, autovacuum, caller count.
2. Physical replicas for GET.
3. Partition for a measured maintenance bottleneck.
4. Separate schedule table if index churn dominates.
5. Shard by customer when primary writes saturate.

Load-test realistic opening dates (28–31), plan mix, month-end, catch-up and concurrent GET. Do not extrapolate 10M results linearly to 1B.
