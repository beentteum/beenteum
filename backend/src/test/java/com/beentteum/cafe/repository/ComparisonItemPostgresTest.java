package com.beentteum.cafe.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.beentteum.cafe.dto.ComparisonItemResponse;
import com.beentteum.cafe.dto.ComparisonItemResponse.Item;
import com.beentteum.cafe.service.ComparisonItemService;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("db")
@Timeout(35)
class ComparisonItemPostgresTest {
    private static final String TEST_DB = "beenteum_cafe_search_test";
    private static final String TEST_URL = "jdbc:postgresql://localhost:5432/" + TEST_DB;
    private DriverManagerDataSource base;
    private DriverManagerDataSource scoped;
    private String schema;
    private JdbcTemplate sql;
    private AnnotationConfigApplicationContext context;
    private ComparisonItemService service;

    @BeforeEach
    void createSchema() {
        String url = System.getenv("COMPARISON_ITEM_TEST_DB_URL");
        String candidate = "comparison_item_" + UUID.randomUUID().toString().replace("-", "");
        createVerifiedSchema(url, () -> {
            base = new DriverManagerDataSource(url, System.getenv("COMPARISON_ITEM_TEST_DB_USER"),
                    System.getenv("COMPARISON_ITEM_TEST_DB_PASSWORD"));
            return new JdbcTemplate(base);
        }, candidate);
        schema = candidate;
        scoped = new DriverManagerDataSource(base.getUrl(), base.getUsername(), base.getPassword());
        var connectionProperties = new Properties();
        connectionProperties.setProperty("currentSchema", schema + ",public");
        connectionProperties.setProperty("socketTimeout", "12");
        scoped.setConnectionProperties(connectionProperties);
        sql = new JdbcTemplate(scoped);
    }

    static void createVerifiedSchema(String url, Supplier<JdbcTemplate> connect, String candidate) {
        if (!TEST_URL.equals(url)) {
            throw new IllegalStateException("COMPARISON_ITEM_TEST_DB_URL must be the approved localhost:5432 test URL");
        }
        var admin = connect.get();
        if (!TEST_DB.equals(admin.queryForObject("SELECT current_database()", String.class))) {
            throw new IllegalStateException("Connected database is not the approved comparison item test database");
        }
        assertThat(admin.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM pg_extension e JOIN pg_namespace n ON n.oid = e.extnamespace
                               WHERE e.extname = 'postgis' AND n.nspname = 'public')
                """, Boolean.class)).as("PostGIS must already be installed in public of the test database").isTrue();
        admin.execute("CREATE SCHEMA " + candidate);
    }

    @AfterEach
    void dropOwnSchema() {
        if (context != null) {
            context.close();
        }
        if (base != null && schema != null) {
            new JdbcTemplate(base).execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    @Test
    void migratesFreshAndEnforcesConstraintsAndCascades() {
        ready();
        insert(1, 1, 1);
        insert(1, 2, 2);
        insert(1, 3, 3);
        insert(2, 1, 1);
        assertRejected("23505", () -> insert(2, 1, 2));
        assertRejected("23505", () -> insert(1, 4, 3));
        assertRejected("23514", () -> insert(1, 4, 4));
        assertRejected("23514", () -> insert(2, 4, 0));
        assertRejected("23502", () -> insert(2, 4, null));
        assertRejected("23503", () -> insert(99, 4, 1));
        assertRejected("23503", () -> insert(2, 99, 2));
        assertThat(sql.queryForObject("SELECT count(created_at) FROM comparison_items", Integer.class)).isEqualTo(4);
        sql.update("DELETE FROM cafes WHERE cafe_id = 1");
        assertPositions(1, "2:2", "3:3");
        insert(2, 4, 1);
        sql.update("DELETE FROM users WHERE user_id = 1");
        assertPositions(1);
        assertPositions(2, "4:1");
    }

    @Test
    void migratesExistingV2DataWithoutChangingIt() {
        migrate("2");
        seed();
        sql.update("UPDATE users SET nickname = 'original' WHERE user_id = 1");
        sql.update("INSERT INTO favorites (user_id,cafe_id) VALUES (1,2)");
        sql.update("""
                INSERT INTO user_terms_consents (user_id,consent_code,terms_version,accepted)
                VALUES (1,'marketing','v1',false)
                """);
        migrate("3");
        assertVersions("1", "2", "3");
        assertThat(sql.queryForObject("SELECT nickname FROM users WHERE user_id = 1", String.class)).isEqualTo("original");
        assertThat(sql.queryForObject("SELECT name FROM cafes WHERE cafe_id = 2", String.class)).isEqualTo("Cafe 2");
        assertThat(sql.queryForObject("SELECT count(*) FROM favorites", Integer.class)).isEqualTo(1);
        assertThat(sql.queryForObject("SELECT count(*) FROM user_terms_consents", Integer.class)).isEqualTo(1);
        assertPositions(1);
    }

    @Test
    void compactsWithoutReplacingRowsAndAppliesInactiveAndOwnershipPolicy() {
        ready();
        service.add("1", "3");
        service.add("1", "1");
        assertThat(service.add("1", "2").canCompare()).isTrue();
        service.add("2", "1");
        sql.update("UPDATE comparison_items SET created_at = '2000-01-01T00:00:00Z' WHERE user_id=1 AND cafe_id=2");
        service.remove("1", "1");
        assertThat(ids(service.add("1", "4"))).containsExactly("3", "2", "4");
        assertThat(sql.queryForObject("""
                SELECT extract(year FROM created_at)::int FROM comparison_items WHERE user_id=1 AND cafe_id=2
                """, Integer.class)).isEqualTo(2000);
        setCafeStatus(2, "INACTIVE");
        assertThat(ids(service.list("1"))).containsExactly("3", "4");
        assertPositions(1, "3:1", "2:2", "4:3");
        setCafeStatus(2, "ACTIVE");
        assertThat(ids(service.list("1"))).containsExactly("3", "2", "4");
        setCafeStatus(2, "INACTIVE");
        assertThat(ids(service.add("1", "4"))).containsExactly("3", "4");
        assertPositions(1, "3:1", "4:2");
        setCafeStatus(2, "ACTIVE");
        sql.update("UPDATE cafes SET name = 'Renamed' WHERE cafe_id = 4");
        assertThat(service.list("1").items()).containsExactly(new Item("3", "Cafe 3"), new Item("4", "Renamed"));
        sql.update("UPDATE users SET status = 'INACTIVE' WHERE user_id = 1");
        assertThatThrownBy(() -> service.clear("1")).isInstanceOfSatisfying(BusinessException.class,
                ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        assertPositions(1, "3:1", "4:2");
        assertPositions(2, "1:1");
    }

    @Test
    void realServiceTransactionRollsBackCleanupAndMovesOnInsertFailure() {
        ready();
        insert(1, 1, 1);
        insert(1, 2, 2);
        insert(1, 3, 3);
        assertThatThrownBy(() -> service.add("1", "4")).isInstanceOfSatisfying(BusinessException.class,
                ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.COMPARISON_LIMIT_EXCEEDED));
        assertPositions(1, "1:1", "2:2", "3:3");
        setCafeStatus(2, "INACTIVE");
        assertThatThrownBy(() -> service.add("1", "99")).isInstanceOfSatisfying(BusinessException.class,
                ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
        assertPositions(1, "1:1", "2:2", "3:3");
        sql.execute("ALTER TABLE comparison_items ADD CONSTRAINT test_reject_cafe_four CHECK (cafe_id <> 4)");
        assertRejected("23514", () -> service.add("1", "4"));
        assertPositions(1, "1:1", "2:2", "3:3");
    }

    @Test
    void concurrentDifferentAddsHaveOneSuccessAndOneLimitError() throws Exception {
        ready();
        insert(1, 1, 1);
        insert(1, 2, 2);
        assertThat(race(1L, pid -> outcome(() -> tracked(pid, () -> service.add("1", "3"))),
                pid -> outcome(() -> tracked(pid, () -> service.add("1", "4"))))).containsExactlyInAnyOrder("OK", "COMPARISON_LIMIT_EXCEEDED");
        assertThat(positions(1)).hasSize(3).startsWith("1:1", "2:2");
        assertThat(positions(1).getLast()).isIn("3:3", "4:3");
    }

    @Test
    void concurrentDuplicateAddsBothSucceed() throws Exception {
        ready();
        assertThat(race(1L, pid -> ids(tracked(pid, () -> service.add("1", "1"))),
                pid -> ids(tracked(pid, () -> service.add("1", "1")))))
                .containsExactly(List.of("1"), List.of("1"));
        assertPositions(1, "1:1");
    }

    @Test
    void concurrentAddAndSingleDeletePreserveOthersAndPositions() throws Exception {
        ready();
        insert(1, 1, 1);
        insert(1, 2, 2);
        insert(2, 1, 1);
        race(1L, pid -> tracked(pid, () -> service.add("1", "3")),
                pid -> tracked(pid, () -> service.remove("1", "1")));
        assertPositions(1, "2:1", "3:2");
        assertPositions(2, "1:1");
    }

    @Test
    void concurrentAddAndClearHaveAValidSerialOutcome() throws Exception {
        ready();
        insert(1, 1, 1);
        race(1L, pid -> tracked(pid, () -> service.add("1", "2")),
                pid -> tracked(pid, () -> service.clear("1")));
        var finalRows = positions(1);
        assertThat(finalRows.equals(List.of()) || finalRows.equals(List.of("2:1"))).isTrue();
    }

    @Test
    void adminDeactivationOfTargetWinsWhileAddWaits() throws Exception {
        ready();
        assertThatThrownBy(() -> duringDeactivation(4, () -> service.add("1", "4")))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
        assertPositions(1);
    }

    @Test
    void deactivationWaitsForAlreadyValidatedAddToCommit() throws Exception {
        ready();
        var adminPid = new CompletableFuture<Integer>();
        try (var pool = Executors.newSingleThreadExecutor()) {
            var admin = transaction().execute(status -> {
                assertThat(ids(service.add("1", "4"))).containsExactly("4");
                int addPid = currentPid();
                var update = pool.submit(() -> tracked(adminPid, () -> {
                    setCafeStatus(4, "INACTIVE");
                    return true;
                }));
                try {
                    awaitBlockedBy(pidOf(adminPid), addPid);
                } catch (Exception failure) {
                    update.cancel(true);
                    throw new IllegalStateException("Could not verify that cafe deactivation waits for the add", failure);
                }
                return update;
            });
            admin.get(8, TimeUnit.SECONDS);
        }
        assertThat(service.list("1").items()).isEmpty();
        assertPositions(1, "4:1");
    }

    @Test
    void putAndSingleDeleteWaitOnAnExistingCafeThatIsNotTheTarget() throws Exception {
        ready();
        insert(1, 1, 1);
        insert(1, 2, 2);
        insert(1, 3, 3);
        assertThat(ids(duringDeactivation(2, () -> service.add("1", "4"))))
                .containsExactly("1", "3", "4");
        assertPositions(1, "1:1", "3:2", "4:3");
        assertThat(ids(duringDeactivation(3, () -> service.remove("1", "1")))).containsExactly("4");
        assertPositions(1, "4:1");
    }

    @Test
    void differentUsersCanShareCafeLocksAndKeepDifferentSelectionOrders() throws Exception {
        ready();
        insert(1, 3, 1);
        insert(1, 1, 2);
        insert(2, 1, 1);
        insert(2, 3, 2);
        var arrived = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var firstPid = new CompletableFuture<Integer>();
        var secondPid = new CompletableFuture<Integer>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> tracked(firstPid, () -> addAndHold("1", arrived, release)));
            var second = pool.submit(() -> tracked(secondPid, () -> addAndHold("2", arrived, release)));
            try {
                assertThat(arrived.await(5, TimeUnit.SECONDS)).as("both add transactions reach pre-commit").isTrue();
                assertThat(pidOf(firstPid)).isNotEqualTo(pidOf(secondPid));
                assertThat(canLockCafeNow(1)).as("shared cafe remains locked before commit").isFalse();
                release.countDown();
                assertThat(ids(first.get(8, TimeUnit.SECONDS))).containsExactly("3", "1", "2");
                assertThat(ids(second.get(8, TimeUnit.SECONDS))).containsExactly("1", "3", "2");
            } finally {
                release.countDown();
                first.cancel(true);
                second.cancel(true);
            }
        }
        assertPositions(1, "3:1", "1:2", "2:3");
        assertPositions(2, "1:1", "3:2", "2:3");
    }

    @Test
    void locksLowerCafeBeforeHigherCafeRegardlessOfSelectionOrder() throws Exception {
        ready();
        insert(1, 3, 1);
        insert(1, 1, 2);
        verifyLockOrderAt(1);
        service.remove("1", "2");
        verifyLockOrderAt(2);
        assertPositions(1, "3:1", "1:2", "2:3");
    }

    @Test
    void cascadeDuringExistingCafeLockFreesCapacityWithoutReordering() throws Exception {
        ready();
        insert(1, 3, 1);
        insert(1, 2, 2);
        insert(1, 1, 3);
        insert(2, 5, 1);
        var result = duringCafeChange(2, true, () -> service.add("1", "4"));
        assertThat(ids(result)).containsExactly("3", "1", "4");
        assertPositions(1, "3:1", "1:2", "4:3");
        assertPositions(2, "5:1");
        assertThat(sql.queryForObject("SELECT count(*) FROM comparison_items WHERE cafe_id=2", Integer.class)).isZero();
    }

    @Test
    void deletedAddTargetReturnsNotFoundAndPreservesExistingList() throws Exception {
        ready();
        insert(1, 3, 1);
        insert(1, 1, 2);
        assertThatThrownBy(() -> duringCafeChange(4, true, () -> service.add("1", "4")))
                .isInstanceOfSatisfying(BusinessException.class, error -> {
                    assertThat(error.getErrorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
                    assertThat(error.getErrorCode().getStatus().value()).isEqualTo(404);
                });
        assertPositions(1, "3:1", "1:2");
    }

    @Test
    void cascadeGapSurvivesReadAndIsCompactedByPutAndSingleDelete() {
        ready();
        for (long userId : List.of(1L, 2L)) {
            insert(userId, 3, 1);
            insert(userId, 2, 2);
            insert(userId, 1, 3);
        }
        sql.update("UPDATE comparison_items SET created_at='2000-01-01T00:00:00Z' WHERE cafe_id=1");
        sql.update("DELETE FROM cafes WHERE cafe_id=2");
        for (long userId : List.of(1L, 2L)) {
            assertPositions(userId, "3:1", "1:3");
            assertThat(ids(service.list(Long.toString(userId)))).containsExactly("3", "1");
            assertPositions(userId, "3:1", "1:3");
        }
        assertThat(ids(service.add("1", "4"))).containsExactly("3", "1", "4");
        assertPositions(1, "3:1", "1:2", "4:3");
        assertThat(ids(service.remove("2", "99"))).containsExactly("3", "1");
        assertPositions(2, "3:1", "1:2");
        assertThat(sql.queryForList("""
                SELECT extract(year FROM created_at)::int FROM comparison_items WHERE cafe_id=1 ORDER BY user_id
                """, Integer.class)).containsExactly(2000, 2000);
    }

    private ComparisonItemResponse addAndHold(String userId, CountDownLatch arrived, CountDownLatch release) {
        var response = service.add(userId, "2");
        arrived.countDown();
        awaitLatch(release);
        return response;
    }

    private void verifyLockOrderAt(long blockedCafe) throws Exception {
        var waiter = new CompletableFuture<Integer>();
        try (var pool = Executors.newSingleThreadExecutor(); Connection gate = scoped.getConnection();
             var lock = gate.prepareStatement("SELECT cafe_id FROM cafes WHERE cafe_id=? FOR UPDATE")) {
            gate.setAutoCommit(false);
            lock.setLong(1, blockedCafe);
            lock.executeQuery().close();
            var request = pool.submit(() -> tracked(waiter, () -> service.add("1", "2")));
            try {
                awaitBlockedBy(pidOf(waiter), backendPid(gate));
                if (blockedCafe == 1) {
                    assertThat(canLockCafeNow(2)).as("cafe 2 is not locked before cafe 1").isTrue();
                } else {
                    assertThat(canLockCafeNow(1)).as("cafe 1 is locked before waiting on cafe 2").isFalse();
                }
                assertThat(canLockCafeNow(3)).as("cafe 3 has not been locked yet").isTrue();
                gate.commit();
                assertThat(ids(request.get(8, TimeUnit.SECONDS))).containsExactly("3", "1", "2");
            } finally {
                gate.rollback();
                request.cancel(true);
            }
        }
    }

    private boolean canLockCafeNow(long cafeId) throws SQLException {
        try (Connection probe = scoped.getConnection();
             var lock = probe.prepareStatement("SELECT cafe_id FROM cafes WHERE cafe_id=? FOR UPDATE NOWAIT")) {
            probe.setAutoCommit(false);
            lock.setLong(1, cafeId);
            try (var result = lock.executeQuery()) {
                assertThat(result.next()).isTrue();
                return true;
            } catch (SQLException exception) {
                if ("55P03".equals(exception.getSQLState())) {
                    return false;
                }
                throw exception;
            } finally {
                probe.rollback();
            }
        }
    }

    private void ready() {
        migrate("3");
        assertVersions("1", "2", "3");
        seed();
        context = new AnnotationConfigApplicationContext();
        context.register(TxConfiguration.class);
        context.registerBean(DataSourceTransactionManager.class, () -> new DataSourceTransactionManager(scoped));
        context.registerBean(ComparisonItemRepository.class,
                () -> new ComparisonItemRepository(new NamedParameterJdbcTemplate(scoped)));
        context.registerBean(ComparisonItemService.class);
        context.refresh();
        service = context.getBean(ComparisonItemService.class);
    }

    private void migrate(String target) {
        Flyway.configure().dataSource(base).schemas(schema).defaultSchema(schema)
                .locations("classpath:db/migration").target(target).load().migrate();
    }

    private void assertVersions(String... versions) {
        assertThat(sql.queryForList("SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank",
                String.class)).containsExactly(versions);
    }

    private void seed() {
        sql.update("""
                INSERT INTO users (user_id,email,password_hash,role)
                VALUES (1,'one@test.invalid','fixture','USER'),(2,'two@test.invalid','fixture','ADMIN')
                """);
        sql.update("INSERT INTO cafes (cafe_id,name) SELECT id, 'Cafe ' || id FROM generate_series(1,6) AS id");
    }

    private void insert(long userId, long cafeId, Integer position) {
        sql.update("INSERT INTO comparison_items (user_id,cafe_id,position) VALUES (?,?,?)", userId, cafeId, position);
    }

    private void setCafeStatus(long cafeId, String status) {
        sql.update("UPDATE cafes SET status = ? WHERE cafe_id = ?", status, cafeId);
    }

    private List<String> positions(long userId) {
        return sql.queryForList("""
                SELECT cafe_id || ':' || position FROM comparison_items WHERE user_id = ? ORDER BY position
                """, String.class, userId);
    }

    private void assertPositions(long userId, String... expected) {
        assertThat(positions(userId)).containsExactly(expected);
    }

    private List<String> ids(ComparisonItemResponse response) {
        return response.items().stream().map(Item::cafeId).toList();
    }

    private String outcome(Runnable action) {
        try {
            action.run();
            return "OK";
        } catch (BusinessException exception) {
            return exception.getErrorCode().name();
        }
    }

    private void assertRejected(String sqlState, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(DataIntegrityViolationException.class,
                ex -> assertThat(((SQLException) ex.getMostSpecificCause()).getSQLState()).isEqualTo(sqlState));
    }

    private <T> List<T> race(long sharedUser, Function<CompletableFuture<Integer>, T> first,
                             Function<CompletableFuture<Integer>, T> second) throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var firstPid = new CompletableFuture<Integer>();
        var secondPid = new CompletableFuture<Integer>();
        try (var pool = Executors.newFixedThreadPool(2); Connection gate = scoped.getConnection()) {
            gate.setAutoCommit(false);
            try (var lock = gate.prepareStatement("SELECT user_id FROM users WHERE user_id = ? FOR UPDATE")) {
                lock.setLong(1, sharedUser);
                lock.executeQuery().close();
            }
            var a = pool.submit(() -> startTogether(() -> first.apply(firstPid), ready, start));
            var b = pool.submit(() -> startTogether(() -> second.apply(secondPid), ready, start));
            try {
                assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
                start.countDown();
                int blocker = backendPid(gate);
                int firstBackend = pidOf(firstPid);
                int secondBackend = pidOf(secondPid);
                assertThat(firstBackend).isNotEqualTo(secondBackend);
                awaitBlockedBy(firstBackend, blocker);
                awaitBlockedBy(secondBackend, blocker);
                gate.commit();
                return List.of(a.get(8, TimeUnit.SECONDS), b.get(8, TimeUnit.SECONDS));
            } finally {
                start.countDown();
                gate.rollback();
                a.cancel(true);
                b.cancel(true);
            }
        }
    }

    private <T> T startTogether(Supplier<T> task, CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        awaitLatch(start);
        return task.get();
    }

    private void awaitLatch(CountDownLatch latch) {
        try {
            assertThat(latch.await(8, TimeUnit.SECONDS)).as("transaction test barrier").isTrue();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted at transaction test barrier", exception);
        }
    }

    private <T> T duringDeactivation(long cafeId, Supplier<T> task) throws Exception {
        return duringCafeChange(cafeId, false, task);
    }

    private <T> T duringCafeChange(long cafeId, boolean delete, Supplier<T> task) throws Exception {
        var waiter = new CompletableFuture<Integer>();
        try (var pool = Executors.newSingleThreadExecutor(); Connection admin = scoped.getConnection()) {
            admin.setAutoCommit(false);
            int pid = backendPid(admin);
            String change = delete ? "DELETE FROM cafes WHERE cafe_id=?"
                    : "UPDATE cafes SET status='INACTIVE' WHERE cafe_id=?";
            try (var lock = admin.prepareStatement("SELECT cafe_id FROM cafes WHERE cafe_id=? FOR UPDATE");
                 var update = admin.prepareStatement(change)) {
                lock.setLong(1, cafeId);
                lock.executeQuery().close();
                update.setLong(1, cafeId);
                assertThat(update.executeUpdate()).isEqualTo(1);
            }
            // The delete remains uncommitted: the first list read sees the old row, then the cafe lock waits.
            var request = pool.submit(() -> tracked(waiter, task));
            try {
                awaitBlockedBy(pidOf(waiter), pid);
                admin.commit();
                return awaitRequest(request);
            } finally {
                admin.rollback();
                request.cancel(true);
            }
        }
    }

    private <T> T awaitRequest(Future<T> request) throws Exception {
        try {
            return request.get(8, TimeUnit.SECONDS);
        } catch (ExecutionException exception) {
            if (exception.getCause() instanceof RuntimeException failure) {
                throw failure;
            }
            throw exception;
        }
    }

    private TransactionTemplate transaction() {
        var transaction = new TransactionTemplate(context.getBean(DataSourceTransactionManager.class));
        transaction.setIsolationLevelName("ISOLATION_READ_COMMITTED");
        return transaction;
    }

    private <T> T tracked(CompletableFuture<Integer> pid, Supplier<T> task) {
        return transaction().execute(status -> {
            pid.complete(currentPid());
            return task.get();
        });
    }

    private int currentPid() {
        return sql.queryForObject("SELECT pg_backend_pid()", Integer.class);
    }

    private int pidOf(CompletableFuture<Integer> pid) throws Exception {
        return pid.get(5, TimeUnit.SECONDS);
    }

    private int backendPid(Connection connection) throws SQLException {
        try (var statement = connection.createStatement(); var rs = statement.executeQuery("SELECT pg_backend_pid()")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private void awaitBlockedBy(int waiter, int blocker) throws SQLException, InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        // A direct connection bypasses Spring's transaction-bound connection.
        try (Connection observer = scoped.getConnection(); var query = observer.prepareStatement("""
                WITH RECURSIVE blockers(pid) AS (
                    SELECT unnest(pg_blocking_pids(?))
                    UNION
                    SELECT unnest(pg_blocking_pids(b.pid)) FROM blockers b WHERE b.pid <> ?
                )
                SELECT EXISTS (SELECT 1 FROM blockers WHERE pid = ?)
                """)) {
            observer.setAutoCommit(true);
            query.setQueryTimeout(2);
            query.setInt(1, waiter);
            query.setInt(2, blocker);
            query.setInt(3, blocker);
            while (System.nanoTime() < deadline) {
                try (var result = query.executeQuery()) {
                    if (result.next() && result.getBoolean(1)) {
                        return;
                    }
                }
                Thread.sleep(20);
            }
        }
        throw new AssertionError("PostgreSQL backend " + waiter + " did not wait on backend " + blocker);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class TxConfiguration {}
}

/** Guard checks use mocks and never open a database connection. */
class ComparisonItemDatabaseSafetyTest {
    @Test
    void rejectsMissingOrUnapprovedUrlBeforeOpeningConnection() {
        for (String url : new String[]{null, "", "jdbc:postgresql://localhost:5432/development",
                "jdbc:postgresql://remote.example:5432/beenteum_cafe_search_test",
                "jdbc:postgresql://localhost:5433/beenteum_cafe_search_test",
                "jdbc:postgresql://localhost:5432/beenteum_cafe_search_test?ssl=false"}) {
            assertThatThrownBy(() -> ComparisonItemPostgresTest.createVerifiedSchema(url, () -> {
                throw new AssertionError("Must reject unapproved URL before connecting");
            }, "unused")).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void rejectsWrongActualDatabaseBeforeAnyDdl() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject("SELECT current_database()", String.class))
                .thenReturn("wrong_database");
        assertThatThrownBy(() -> ComparisonItemPostgresTest.createVerifiedSchema(
                "jdbc:postgresql://localhost:5432/beenteum_cafe_search_test", () -> jdbc, "unused"))
                .isInstanceOf(IllegalStateException.class);
        verify(jdbc).queryForObject("SELECT current_database()", String.class);
        verifyNoMoreInteractions(jdbc);
    }
}
