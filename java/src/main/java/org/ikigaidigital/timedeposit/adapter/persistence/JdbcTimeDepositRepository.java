package org.ikigaidigital.timedeposit.adapter.persistence;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.ikigaidigital.timedeposit.application.DepositPage;
import org.ikigaidigital.timedeposit.application.DepositQuery;
import org.ikigaidigital.timedeposit.application.DepositSort;
import org.ikigaidigital.timedeposit.application.DepositView;
import org.ikigaidigital.timedeposit.application.TimeDepositRepository;
import org.ikigaidigital.timedeposit.application.WithdrawalView;
import org.ikigaidigital.timedeposit.domain.AccrualSchedule;
import org.ikigaidigital.timedeposit.domain.Deposit;
import org.ikigaidigital.timedeposit.domain.PlanType;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** PostgreSQL implementation with explicit, parameterized SQL (no ORM). */
@Repository
class JdbcTimeDepositRepository implements TimeDepositRepository {

    private final JdbcClient jdbc;
    private final NamedParameterJdbcTemplate namedJdbc;

    JdbcTimeDepositRepository(JdbcClient jdbc, NamedParameterJdbcTemplate namedJdbc) {
        this.jdbc = jdbc;
        this.namedJdbc = namedJdbc;
    }

    @Override
    public DepositPage findPage(DepositQuery query, LocalDate today) {
        StringBuilder sql = new StringBuilder("SELECT id, plan_type, opened_on, balance FROM time_deposits WHERE TRUE");
        Map<String, Object> params = new HashMap<>();
        if (query.planType() != null) {
            sql.append(" AND plan_type = :planType");
            params.put("planType", query.planType().code());
        }
        if (query.minDays() != null) {
            // days >= minDays  <=>  opened_on <= today - minDays (uses the opened_on index; no stored age)
            sql.append(" AND opened_on <= :latestOpenedOn");
            params.put("latestOpenedOn", today.minusDays(query.minDays()));
        }
        sql.append(" ORDER BY ").append(orderBy(query.sort())).append(" LIMIT :limit OFFSET :offset");
        params.put("limit", query.size() + 1);  // one extra row tells whether a next page exists; no COUNT(*)
        params.put("offset", query.offset());

        List<DepositRow> rows = jdbc.sql(sql.toString()).params(params).query(JdbcTimeDepositRepository::depositRow).list();
        boolean hasNext = rows.size() > query.size();
        List<DepositRow> content = hasNext ? rows.subList(0, query.size()) : rows;

        Map<Long, List<WithdrawalView>> withdrawals = latestWithdrawals(content, query.withdrawalLimit());
        List<DepositView> views = content.stream()
                .map(row -> new DepositView(row.id(), row.planType(), row.balance(),
                        AccrualSchedule.ageInDays(row.openedOn(), today),
                        withdrawals.getOrDefault(row.id(), List.of())))
                .toList();
        return new DepositPage(views, hasNext);
    }

    /** Trusted SQL fragments only; client input never reaches the ORDER BY clause. */
    private static String orderBy(DepositSort sort) {
        return switch (sort) {
            case ID_ASC -> "id ASC";
            case ID_DESC -> "id DESC";
            // age = today - opened_on, so ascending age is descending opened_on
            case DAYS_ASC -> "opened_on DESC, id ASC";
            case DAYS_DESC -> "opened_on ASC, id DESC";
        };
    }

    private Map<Long, List<WithdrawalView>> latestWithdrawals(List<DepositRow> deposits, int limit) {
        Map<Long, List<WithdrawalView>> byDeposit = new LinkedHashMap<>();
        if (deposits.isEmpty() || limit == 0) {
            return byDeposit;
        }
        // Bound nested withdrawals to prevent unbounded response payloads.
        // The full ledger stays stored but is not exposed by this two-route API.
        jdbc.sql("""
                        SELECT d.id AS deposit_id, w.id, w.amount, w.date
                        FROM time_deposits d
                        CROSS JOIN LATERAL (
                            SELECT id, amount, date
                            FROM withdrawals
                            WHERE time_deposit_id = d.id
                            ORDER BY date DESC, id DESC
                            LIMIT :limit
                        ) w
                        WHERE d.id IN (:ids)
                        ORDER BY d.id, w.date DESC, w.id DESC
                        """)
                .param("limit", limit)
                .param("ids", deposits.stream().map(DepositRow::id).toList())
                .query((rs, n) -> {
                    byDeposit.computeIfAbsent(rs.getLong("deposit_id"), id -> new ArrayList<>())
                            .add(new WithdrawalView(rs.getLong("id"), rs.getBigDecimal("amount"),
                                    rs.getObject("date", LocalDate.class)));
                    return null;
                })
                .list();
        return byDeposit;
    }

    @Override
    public List<Deposit> lockDue(LocalDate asOf, int limit) {
        return jdbc.sql("""
                        SELECT id, plan_type, opened_on, balance, last_accrual_on, next_accrual_on
                        FROM time_deposits
                        WHERE next_accrual_on <= :asOf
                        ORDER BY next_accrual_on, id
                        LIMIT :limit
                        FOR UPDATE SKIP LOCKED
                        """)
                .param("asOf", asOf)
                .param("limit", limit)
                .query((rs, n) -> new Deposit(
                        rs.getLong("id"),
                        readPlanType(rs),
                        rs.getObject("opened_on", LocalDate.class),
                        rs.getBigDecimal("balance"),
                        rs.getObject("last_accrual_on", LocalDate.class),
                        rs.getObject("next_accrual_on", LocalDate.class)))
                .list();
    }

    /** Rows were locked by {@link #lockDue} in this transaction, so a plain update by id is safe. */
    @Override
    public void save(List<Deposit> deposits) {
        if (deposits.isEmpty()) {
            return;
        }
        SqlParameterSource[] batch = deposits.stream()
                .map(d -> new MapSqlParameterSource()
                        .addValue("id", d.id())
                        .addValue("balance", d.balance())
                        .addValue("last", d.lastAccrualOn(), Types.DATE)
                        .addValue("next", d.nextAccrualOn(), Types.DATE))
                .toArray(SqlParameterSource[]::new);
                
        namedJdbc.batchUpdate("""
                UPDATE time_deposits
                SET balance = :balance, last_accrual_on = :last, next_accrual_on = :next
                WHERE id = :id
                """, batch);
    }

    @Override
    public boolean anyDue(LocalDate asOf) {
        return Boolean.TRUE.equals(jdbc.sql(
                        "SELECT EXISTS (SELECT 1 FROM time_deposits WHERE next_accrual_on <= :asOf)")
                .param("asOf", asOf)
                .query(Boolean.class)
                .single());
    }

    private static DepositRow depositRow(ResultSet rs, int rowNum) throws SQLException {
        return new DepositRow(
                rs.getLong("id"),
                readPlanType(rs),
                rs.getObject("opened_on", LocalDate.class),
                rs.getBigDecimal("balance"));
    }

    private static PlanType readPlanType(ResultSet rs) throws SQLException {
        return PlanType.fromCode(rs.getString("plan_type")).orElseThrow();
    }

    private record DepositRow(long id, PlanType planType, LocalDate openedOn, BigDecimal balance) {
    }
}
