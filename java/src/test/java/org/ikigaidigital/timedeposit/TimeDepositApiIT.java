package org.ikigaidigital.timedeposit;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.ikigaidigital.timedeposit.adapter.web.model.AccrualResultDto;
import org.ikigaidigital.timedeposit.adapter.web.model.DepositSliceDto;
import org.ikigaidigital.timedeposit.adapter.web.model.PlanTypeDto;
import org.ikigaidigital.timedeposit.adapter.web.model.TimeDepositDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;
import javax.sql.DataSource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "time-deposit.accrual.batch-size=100")
@Import({PostgresContainerConfiguration.class, TimeDepositApiIT.FixedClock.class})
class TimeDepositApiIT {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 1);

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(TODAY.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        }
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    DataSource dataSource;

    RestClient http;

    @BeforeEach
    void setUp() {
        http = RestClient.create("http://localhost:" + port);
        jdbc.sql("TRUNCATE withdrawals, time_deposits RESTART IDENTITY").update();
    }

    @Nested
    class ListTimeDeposits {

        @Test
        void returnsTheFirstSliceWithDefaultsAndNoTotals() {
            for (int i = 0; i < 21; i++) {
                deposit("basic", TODAY.minusDays(10), "100.00");
            }

            ResponseEntity<String> raw = get("/api/v1/time-deposits", String.class);
            DepositSliceDto slice = get("/api/v1/time-deposits", DepositSliceDto.class).getBody();

            assertThat(raw.getStatusCode().value()).isEqualTo(200);
            assertThat(raw.getBody()).doesNotContain("total");
            assertThat(slice.content()).hasSize(20);
            assertThat(slice.content()).extracting(TimeDepositDto::id).startsWith(1L, 2L, 3L);
            assertThat(slice.page()).isZero();
            assertThat(slice.size()).isEqualTo(20);
            assertThat(slice.hasNext()).isTrue();
            assertThat(slice.hasPrevious()).isFalse();
        }

        @Test
        void lastPageHasNoNextAndHasPrevious() {
            for (int i = 0; i < 21; i++) {
                deposit("basic", TODAY.minusDays(10), "100.00");
            }

            DepositSliceDto slice = get("/api/v1/time-deposits?page=1", DepositSliceDto.class).getBody();

            assertThat(slice.content()).extracting(TimeDepositDto::id).containsExactly(21L);
            assertThat(slice.hasNext()).isFalse();
            assertThat(slice.hasPrevious()).isTrue();
        }

        @Test
        void derivesDaysFromTheOpeningDateAndMapsAllFields() {
            deposit("premium", TODAY.minusDays(60), "1050.00");

            TimeDepositDto dto = get("/api/v1/time-deposits", DepositSliceDto.class).getBody().content().get(0);

            assertThat(dto.planType()).isEqualTo(PlanTypeDto.PREMIUM);
            assertThat(dto.balance()).isEqualByComparingTo("1050.00");
            assertThat(dto.days()).isEqualTo(60);
            assertThat(dto.withdrawals()).isEmpty();
        }

        @Test
        void filtersByPlanTypeAndMinDays() {
            deposit("basic", TODAY.minusDays(10), "1.00");
            long oldBasic = deposit("basic", TODAY.minusDays(90), "1.00");
            deposit("student", TODAY.minusDays(90), "1.00");

            DepositSliceDto slice = get("/api/v1/time-deposits?planType=basic&minDays=90", DepositSliceDto.class).getBody();

            assertThat(slice.content()).extracting(TimeDepositDto::id).containsExactly(oldBasic);
        }

        @Test
        void sortsByDerivedDays() {
            long young = deposit("basic", TODAY.minusDays(5), "1.00");
            long old = deposit("basic", TODAY.minusDays(500), "1.00");
            long middle = deposit("basic", TODAY.minusDays(50), "1.00");

            assertThat(get("/api/v1/time-deposits?sort=days,desc", DepositSliceDto.class).getBody().content())
                    .extracting(TimeDepositDto::id).containsExactly(old, middle, young);
            assertThat(get("/api/v1/time-deposits?sort=days,asc", DepositSliceDto.class).getBody().content())
                    .extracting(TimeDepositDto::id).containsExactly(young, middle, old);
            assertThat(get("/api/v1/time-deposits?sort=id,desc", DepositSliceDto.class).getBody().content())
                    .extracting(TimeDepositDto::id).containsExactly(middle, old, young);
        }

        @Test
        void nestsOnlyTheLatestWithdrawalsUpToTheLimit() {
            long id = deposit("basic", TODAY.minusDays(100), "500.00");
            withdrawal(id, "10.00", TODAY.minusDays(30));
            long latest = withdrawal(id, "20.00", TODAY.minusDays(5));
            long sameDayHigherId = withdrawal(id, "30.00", TODAY.minusDays(5));

            TimeDepositDto limited = get("/api/v1/time-deposits?withdrawalLimit=2", DepositSliceDto.class)
                    .getBody().content().get(0);
            TimeDepositDto none = get("/api/v1/time-deposits?withdrawalLimit=0", DepositSliceDto.class)
                    .getBody().content().get(0);
            TimeDepositDto byDefault = get("/api/v1/time-deposits", DepositSliceDto.class).getBody().content().get(0);

            assertThat(limited.withdrawals()).extracting(w -> w.id()).containsExactly(sameDayHigherId, latest);
            assertThat(limited.withdrawals().get(0).amount()).isEqualByComparingTo("30.00");
            assertThat(limited.withdrawals().get(0).date()).isEqualTo(TODAY.minusDays(5));
            assertThat(none.withdrawals()).isEmpty();
            assertThat(byDefault.withdrawals()).hasSize(3);
        }

        @Test
        void rejectsParametersOutsideTheContract() {
            for (String query : List.of("size=101", "size=0", "page=-1", "page=101&size=100", "sort=balance,asc",
                    "planType=gold", "minDays=-1", "withdrawalLimit=51")) {
                assertThat(get("/api/v1/time-deposits?" + query, String.class).getStatusCode().value())
                        .as(query).isEqualTo(400);
            }
            assertThat(get("/api/v1/time-deposits?page=100&size=100", String.class).getStatusCode().value())
                    .isEqualTo(200);
        }
    }

    @Nested
    class AccrueDueInterest {

        @Test
        void appliesOneCycleAndSchedulesTheNextAnniversary() {
            // opened 2026-10-15: cycle 1 due 2026-11-15 at 31 days
            long id = deposit("basic", LocalDate.of(2026, 10, 15), "1000.00");

            AccrualResultDto result = accrue("{\"asOf\":\"2026-12-01\"}");

            assertThat(result).isEqualTo(new AccrualResultDto(TODAY, 1, 1, false));
            assertThat(state(id)).isEqualTo(new State(new BigDecimal("1000.83"), LocalDate.of(2026, 11, 15), LocalDate.of(2026, 12, 15)));
        }

        @Test
        void advancesTheScheduleEvenWhenNoInterestIsDue() {
            // premium at 31 days: below the 45-day threshold
            long id = deposit("premium", LocalDate.of(2026, 10, 15), "1000.00");

            AccrualResultDto result = accrue("{\"asOf\":\"2026-12-01\"}");

            assertThat(result.processed()).isEqualTo(1);
            assertThat(result.updated()).isZero();
            assertThat(state(id)).isEqualTo(new State(new BigDecimal("1000.00"), LocalDate.of(2026, 11, 15), LocalDate.of(2026, 12, 15)));
        }

        @Test
        void ignoresDepositsNotYetDue() {
            long id = deposit("basic", LocalDate.of(2026, 11, 20), "1000.00");

            AccrualResultDto result = accrue("{\"asOf\":\"2026-12-01\"}");

            assertThat(result).isEqualTo(new AccrualResultDto(TODAY, 0, 0, false));
            assertThat(state(id).lastAccrualOn()).isNull();
        }

        @Test
        void catchesUpEveryMissedCycleInOneCallUsingTheAgeAtEachDueDate() {
            // four months late: due 09-01 (31 d), 10-01 (61 d), 11-01 (92 d), 12-01 (122 d)
            long id = deposit("basic", LocalDate.of(2026, 8, 1), "1000.00");

            AccrualResultDto result = accrue("{\"asOf\":\"2026-12-01\"}");

            assertThat(result).isEqualTo(new AccrualResultDto(TODAY, 1, 1, false));
            // compounded monthly: 1000.83 -> 1001.66 -> 1002.49 -> 1003.33
            assertThat(state(id)).isEqualTo(new State(new BigDecimal("1003.33"), LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1)));
            assertThat(accrue("{\"asOf\":\"2026-12-01\"}").processed()).isZero();
        }

        @Test
        void stopsSchedulingAStudentDepositAfterItsLastEligibleCycle() {
            // last cycle 2026-10-01; next due 2026-11-01 at 365 days still earns; 2026-12-01 (395 days) never would
            long id = deposit("student", LocalDate.of(2025, 11, 1), "1000.00", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 1));

            accrue(null);

            assertThat(state(id)).isEqualTo(new State(new BigDecimal("1002.50"), LocalDate.of(2026, 11, 1), null));
        }

        @Test
        void defaultsAsOfToTodayAndRejectsFutureDates() {
            assertThat(accrue(null).asOf()).isEqualTo(TODAY);
            assertThat(http.post().uri("/api/v1/time-deposits/interest-accruals")
                    .contentType(MediaType.APPLICATION_JSON).body("{\"asOf\":\"2026-12-02\"}")
                    .retrieve().onStatus(HttpStatusCode::isError, (request, response) -> { })
                    .toBodilessEntity().getStatusCode().value()).isEqualTo(400);
        }

        @Test
        void callerCanBoundTheBatchSize() {
            for (int i = 0; i < 5; i++) {
                deposit("basic", LocalDate.of(2026, 10, 15), "1000.00");
            }

            AccrualResultDto first = accrue("{\"asOf\":\"2026-12-01\",\"limit\":2}");

            assertThat(first.processed()).isEqualTo(2);
            assertThat(first.hasMore()).isTrue();
            assertThat(accrue("{\"limit\":5000}").processed()).isEqualTo(3);
            for (String body : java.util.List.of("{\"limit\":0}", "{\"limit\":5001}")) {
                assertThat(http.post().uri("/api/v1/time-deposits/interest-accruals")
                        .contentType(MediaType.APPLICATION_JSON).body(body)
                        .retrieve().onStatus(HttpStatusCode::isError, (request, response) -> { })
                        .toBodilessEntity().getStatusCode().value()).as(body).isEqualTo(400);
            }
        }

        @Test
        void skipsRowsLockedByAnotherTransactionInsteadOfWaiting() throws Exception {
            long locked = deposit("basic", LocalDate.of(2026, 10, 15), "1000.00");
            long free = deposit("basic", LocalDate.of(2026, 10, 15), "1000.00");

            try (Connection other = dataSource.getConnection()) {
                other.setAutoCommit(false);
                try (PreparedStatement lock = other.prepareStatement("SELECT id FROM time_deposits WHERE id = ? FOR UPDATE")) {
                    lock.setLong(1, locked);
                    lock.executeQuery();
                }

                // Without SKIP LOCKED these calls would block on the locked row; fail fast instead of hanging.
                AccrualResultDto first = CompletableFuture.supplyAsync(() -> accrue("{\"asOf\":\"2026-12-01\"}"))
                        .get(5, TimeUnit.SECONDS);
                AccrualResultDto second = CompletableFuture.supplyAsync(() -> accrue("{\"asOf\":\"2026-12-01\"}"))
                        .get(5, TimeUnit.SECONDS);

                assertThat(first).isEqualTo(new AccrualResultDto(TODAY, 1, 1, true));
                assertThat(second).isEqualTo(new AccrualResultDto(TODAY, 0, 0, true));  // only the locked row is left
                assertThat(state(free).lastAccrualOn()).isEqualTo(LocalDate.of(2026, 11, 15));
                assertThat(state(locked).lastAccrualOn()).isNull();
                other.rollback();
            }

            assertThat(accrue("{\"asOf\":\"2026-12-01\"}")).isEqualTo(new AccrualResultDto(TODAY, 1, 1, false));
        }

        @Test
        void concurrentCallersShareTheWorkWithoutDoubleInterest() throws Exception {
            int deposits = 2_500;
            jdbc.sql("""
                    INSERT INTO time_deposits (plan_type, opened_on, balance, next_accrual_on)
                    SELECT 'basic', DATE '2026-10-15', 1000.00, DATE '2026-11-15'
                    FROM generate_series(1, :n)
                    """).param("n", deposits).update();

            ExecutorService pool = Executors.newFixedThreadPool(8);
            List<Callable<Integer>> callers = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                callers.add(() -> {
                    int processed = 0;
                    AccrualResultDto result;
                    do {
                        result = accrue("{\"asOf\":\"2026-12-01\"}");
                        processed += result.processed();
                        if (result.processed() == 0 && result.hasMore()) {
                            Thread.sleep(20);  // rows held by other callers: back off instead of spinning
                        }
                    } while (result.hasMore());
                    return processed;
                });
            }
            int total = 0;
            for (Future<Integer> future : pool.invokeAll(callers)) {
                total += future.get();
            }
            pool.shutdown();

            assertThat(total).isEqualTo(deposits);
            assertThat(jdbc.sql("""
                    SELECT count(*) FROM time_deposits
                    WHERE balance = 1000.83 AND last_accrual_on = DATE '2026-11-15' AND next_accrual_on = DATE '2026-12-15'
                    """).query(Integer.class).single()).isEqualTo(deposits);
        }
    }

    @Test
    void swaggerUiServesTheContract() {
        ResponseEntity<String> contract = get("/openapi.yaml", String.class);

        assertThat(contract.getStatusCode().value()).isEqualTo(200);
        assertThat(contract.getBody()).contains("title: Time Deposit API", "/api/v1/time-deposits/interest-accruals");
        assertThat(get("/swagger-ui/index.html", String.class).getStatusCode().value()).isEqualTo(200);
        assertThat(get("/v3/api-docs/swagger-config", String.class).getBody()).contains("\"url\":\"/openapi.yaml\"");
    }

    record State(BigDecimal balance, LocalDate lastAccrualOn, LocalDate nextAccrualOn) {
    }

    private <T> ResponseEntity<T> get(String uri, Class<T> type) {
        return http.get().uri(uri).retrieve().onStatus(HttpStatusCode::isError, (request, response) -> { })
                .toEntity(type);
    }

    private AccrualResultDto accrue(String body) {
        RestClient.RequestBodySpec request = http.post().uri("/api/v1/time-deposits/interest-accruals");
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).body(body);
        }
        return request.retrieve().body(AccrualResultDto.class);
    }

    private long deposit(String plan, LocalDate openedOn, String balance) {
        return deposit(plan, openedOn, balance, null, openedOn.plusMonths(1));
    }

    private long deposit(String plan, LocalDate openedOn, String balance, LocalDate lastAccrualOn, LocalDate nextAccrualOn) {
        return jdbc.sql("""
                        INSERT INTO time_deposits (plan_type, opened_on, balance, last_accrual_on, next_accrual_on)
                        VALUES (:plan, :openedOn, :balance, :last, :next) RETURNING id
                        """)
                .param("plan", plan).param("openedOn", openedOn).param("balance", new BigDecimal(balance))
                .param("last", lastAccrualOn).param("next", nextAccrualOn)
                .query(Long.class).single();
    }

    private long withdrawal(long depositId, String amount, LocalDate date) {
        return jdbc.sql("""
                        INSERT INTO withdrawals (time_deposit_id, amount, date)
                        VALUES (:depositId, :amount, :date) RETURNING id
                        """)
                .param("depositId", depositId).param("amount", new BigDecimal(amount)).param("date", date)
                .query(Long.class).single();
    }

    private State state(long id) {
        return jdbc.sql("SELECT balance, last_accrual_on, next_accrual_on FROM time_deposits WHERE id = :id")
                .param("id", id)
                .query((rs, n) -> new State(rs.getBigDecimal("balance"), rs.getObject("last_accrual_on", LocalDate.class),
                        rs.getObject("next_accrual_on", LocalDate.class)))
                .single();
    }
}
