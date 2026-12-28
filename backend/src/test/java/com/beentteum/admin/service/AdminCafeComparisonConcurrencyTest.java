package com.beentteum.admin.service;

import com.beentteum.admin.repository.*;
import com.beentteum.admin.validation.*;
import com.beentteum.audit.repository.AuditLogRepository;
import com.beentteum.audit.service.AuditLogService;
import com.beentteum.cafe.repository.ComparisonItemRepository;
import com.beentteum.cafe.service.ComparisonItemService;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Real JDBC transactions and PostgreSQL blocking evidence; only initial admin access is mocked. */
@Tag("db")
class AdminCafeComparisonConcurrencyTest {
    private static final String DB = "beenteum_cafe_search_test";
    private static final String USER = "beenteum_test";
    private static final String URL = "jdbc:postgresql://localhost:5432/" + DB;
    private final JsonMapper mapper = JsonMapper.builder().build();
    private JdbcTemplate root, sql;
    private String schema;
    private AnnotationConfigApplicationContext context;
    private ValidatorFactory factory;
    private TransactionTemplate tx;
    private AdminCafeService admin;
    private ComparisonItemService comparison;

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement(proxyTargetClass = true)
    static class TxConfig {}

    @BeforeEach
    void setUp() {
        String url = required("COMPARISON_ITEM_TEST_DB_URL");
        String user = required("COMPARISON_ITEM_TEST_DB_USER");
        String password = required("COMPARISON_ITEM_TEST_DB_PASSWORD");
        if (!URL.equals(url) || !USER.equals(user)) throw new IllegalStateException("Use the approved local comparison test DB and account");
        root = new JdbcTemplate(new DriverManagerDataSource(url + "?connectTimeout=5&socketTimeout=25", user, password));
        assertEquals(Boolean.TRUE, root.queryForObject("""
                SELECT current_database() = ? AND current_user = ? AND session_user = ?
                  AND NOT r.rolsuper AND NOT r.rolcreatedb AND NOT r.rolcreaterole
                  AND NOT r.rolreplication AND NOT r.rolbypassrls
                  AND has_database_privilege(current_user, current_database(), 'CREATE')
                  AND EXISTS (SELECT 1 FROM pg_extension e JOIN pg_namespace n ON n.oid=e.extnamespace
                              WHERE e.extname='postgis' AND n.nspname='public')
                FROM pg_roles r WHERE r.rolname=current_user
                """, Boolean.class, DB, USER, USER));
        String candidate = "admin_cafe_cross_" + UUID.randomUUID().toString().replace("-", "");
        root.execute("CREATE SCHEMA " + candidate);
        schema = candidate;
        String scopedUrl = url + "?currentSchema=" + schema + ",public&connectTimeout=5&socketTimeout=25";
        var ds = new DriverManagerDataSource(scopedUrl, user, password);
        sql = new JdbcTemplate(ds);
        assertEquals(schema, sql.queryForObject("SELECT current_schema()", String.class));
        assertEquals(4, Flyway.configure().dataSource(scopedUrl, user, password)
                .locations("classpath:db/migration").schemas(schema).defaultSchema(schema)
                .createSchemas(false).cleanDisabled(true).baselineOnMigrate(false).target("4").load().migrate().migrationsExecuted);
        sql.update("INSERT INTO users(user_id,email,password_hash,role,status) VALUES (1,'member@test.invalid','fixture','USER','ACTIVE'),(2,'admin@test.invalid','fixture','ADMIN','ACTIVE')");
        sql.update("""
                INSERT INTO cafes(cafe_id,name,address,location,status) VALUES
                (1,'Cafe A','서울시 성동구 행당동',ST_SetSRID(ST_MakePoint(127.037,37.561),4326),'ACTIVE'),
                (2,'Cafe B','서울시 광진구 화양동',ST_SetSRID(ST_MakePoint(127.07,37.54),4326),'ACTIVE'),
                (3,'Cafe C','서울시 관악구 봉천동',ST_SetSRID(ST_MakePoint(126.95,37.48),4326),'INACTIVE')
                """);
        var named = new NamedParameterJdbcTemplate(ds);
        var access = mock(AdminCafeAccessValidator.class);
        when(access.validateAdmin("2")).thenReturn(2L);
        factory = Validation.buildDefaultValidatorFactory();
        var validator = new AdminCafeValidator();
        var patchValidator = new AdminCafePatchValidator();
        var createValidator = new AdminCafeCreateValidator(patchValidator, validator, factory.getValidator(), mapper);
        var merger = new AdminCafePatchMerger(patchValidator, validator, factory.getValidator());
        context = new AnnotationConfigApplicationContext();
        context.register(TxConfig.class);
        context.registerBean("transactionManager", DataSourceTransactionManager.class, () -> new DataSourceTransactionManager(ds));
        context.registerBean(AdminCafeRepository.class, () -> new AdminCafeRepository(named, mapper));
        context.registerBean(AdminCafeAccessValidator.class, () -> access);
        context.registerBean(AdminCafeCreateValidator.class, () -> createValidator);
        context.registerBean(AdminCafePatchMerger.class, () -> merger);
        context.registerBean(AdminCafeWriteAccessValidator.class, () -> new AdminCafeWriteAccessValidator(access, named));
        context.registerBean(AuditLogRepository.class, () -> new AuditLogRepository(named));
        context.registerBean(AuditLogService.class, () -> new AuditLogService(context.getBean(AuditLogRepository.class), mapper));
        context.registerBean(AdminCafeAuditRepository.class, () -> new AdminCafeAuditRepository(named, context.getBean(AuditLogService.class), mapper));
        context.registerBean(ComparisonItemRepository.class, () -> new ComparisonItemRepository(named));
        context.registerBean(AdminCafeService.class);
        context.registerBean(ComparisonItemService.class);
        context.refresh();
        admin = context.getBean(AdminCafeService.class);
        comparison = context.getBean(ComparisonItemService.class);
        tx = new TransactionTemplate(context.getBean(DataSourceTransactionManager.class));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        tx.setTimeout(20);
    }

    @AfterEach
    void tearDown() {
        try {
            if (context != null) context.close();
        } finally {
            try {
                if (factory != null) factory.close();
            } finally {
                if (schema != null) root.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }

    @Test
    void comparisonAddBeforeAdminUpdate() throws Exception {
        overlap(() -> comparison.add("1", "1"), this::update, null);
        assertUpdated();
        assertEquals(List.of(1L), stored());
        assertEquals(List.of("1"), visible());
    }

    @Test
    void adminUpdateBeforeComparisonAdd() throws Exception {
        overlap(this::update, () -> comparison.add("1", "1"), null);
        assertUpdated();
        assertEquals(List.of(1L), stored());
        assertEquals(List.of("1"), visible());
    }

    @Test
    void comparisonAddBeforeAdminDeactivation() throws Exception {
        overlap(() -> comparison.add("1", "1"), () -> admin.deleteCafe("2", 1L), null);
        assertInactive();
        assertEquals(List.of(1L), stored());
        assertTrue(visible().isEmpty());
    }

    @Test
    void adminDeactivationBeforeComparisonAdd() throws Exception {
        overlap(() -> admin.deleteCafe("2", 1L), () -> comparison.add("1", "1"), ErrorCode.RESOURCE_NOT_FOUND);
        assertInactive();
        assertTrue(stored().isEmpty());
        assertTrue(visible().isEmpty());
        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, assertThrows(BusinessException.class, this::update).getErrorCode());
        assertEquals(0L, countAudit("UPDATE"));
    }

    @Test
    void comparisonCleanupBeforeAdminUpdate() throws Exception {
        sql.update("INSERT INTO comparison_items(user_id,cafe_id,position) VALUES (1,3,1),(1,1,2),(1,2,3)");
        overlap(() -> comparison.remove("1", "2"), this::update, null);
        assertUpdated();
        assertEquals(List.of(1L), stored());
        assertEquals(1, sql.queryForObject("SELECT position FROM comparison_items WHERE user_id=1 AND cafe_id=1", Integer.class));
        assertEquals(List.of("1"), visible());
    }

    @Test
    void adminUpdateBeforeComparisonCleanup() throws Exception {
        sql.update("INSERT INTO comparison_items(user_id,cafe_id,position) VALUES (1,3,1),(1,1,2),(1,2,3)");
        overlap(this::update, () -> comparison.remove("1", "2"), null);
        assertUpdated();
        assertEquals(List.of(1L), stored());
        assertEquals(1, sql.queryForObject("SELECT position FROM comparison_items WHERE user_id=1 AND cafe_id=1", Integer.class));
        assertEquals(List.of("1"), visible());
    }

    // Hold the first actual service transaction open after the call returns. Start the
    // second actual service in a different transaction, and prove it is blocked by
    // the first PostgreSQL backend before releasing the first transaction to commit.
    private void overlap(Runnable first, Runnable second, ErrorCode expectedSecondError) throws Exception {
        var held = new CompletableFuture<Integer>();
        var started = new CompletableFuture<Integer>();
        var release = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        Future<?> a = pool.submit(() -> {
            try {
                tx.executeWithoutResult(status -> {
                    int pid = pid();
                    first.run();
                    held.complete(pid);
                    await(release);
                });
            } catch (RuntimeException | Error e) {
                held.completeExceptionally(e);
                throw e;
            }
        });
        try {
            int firstPid = held.get(10, TimeUnit.SECONDS);
            Future<?> b = pool.submit(() -> {
                try {
                    tx.executeWithoutResult(status -> {
                        started.complete(pid());
                        second.run();
                    });
                } catch (RuntimeException | Error e) {
                    started.completeExceptionally(e);
                    throw e;
                }
            });
            int secondPid = started.get(5, TimeUnit.SECONDS);
            assertNotEquals(firstPid, secondPid);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            boolean blocked = false;
            while (System.nanoTime() < deadline) {
                if (Boolean.TRUE.equals(sql.queryForObject("SELECT ? = ANY(pg_blocking_pids(?))", Boolean.class, firstPid, secondPid))) {
                    blocked = true;
                    break;
                }
                if (b.isDone()) break;
                Thread.sleep(25);
            }
            assertTrue(blocked, "Second transaction must be blocked by first PostgreSQL backend");
            assertFalse(b.isDone());
            release.countDown();
            a.get(10, TimeUnit.SECONDS);
            if (expectedSecondError == null) {
                b.get(10, TimeUnit.SECONDS);
            } else {
                var e = assertThrows(ExecutionException.class, () -> b.get(10, TimeUnit.SECONDS));
                var business = assertInstanceOf(BusinessException.class, e.getCause());
                assertEquals(expectedSecondError, business.getErrorCode());
            }
        } finally {
            release.countDown();
            pool.shutdown();
            if (!pool.awaitTermination(35, TimeUnit.SECONDS)) {
                pool.shutdownNow();
                assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS), "Worker threads did not terminate");
            }
        }
    }

    private int pid() {
        return sql.queryForObject("SELECT pg_backend_pid()", Integer.class);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(15, TimeUnit.SECONDS)) throw new AssertionError("Commit release timed out");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    private void update() {
        admin.updateCafe("2", 1L, mapper.readTree("{\"name\":\"Cafe A updated\"}"));
    }

    private void assertUpdated() {
        assertEquals("Cafe A updated", sql.queryForObject("SELECT name FROM cafes WHERE cafe_id=1", String.class));
        assertEquals("ACTIVE", sql.queryForObject("SELECT status FROM cafes WHERE cafe_id=1", String.class));
        assertEquals(1L, countAudit("UPDATE"));
        assertEquals(1L, sql.queryForObject("""
                SELECT count(*) FROM admin_audit_logs WHERE admin_id=2 AND target_id=1 AND target_type='CAFE' AND action='UPDATE'
                AND before_value #>> '{cafe,name}'='Cafe A' AND after_value #>> '{cafe,name}'='Cafe A updated'
                """, Long.class));
        assertEquals(0L, countAudit("DEACTIVATE"));
    }

    private void assertInactive() {
        assertEquals("INACTIVE", sql.queryForObject("SELECT status FROM cafes WHERE cafe_id=1", String.class));
        assertEquals(1L, countAudit("DEACTIVATE"));
        assertEquals(1L, sql.queryForObject("""
                SELECT count(*) FROM admin_audit_logs WHERE admin_id=2 AND target_id=1 AND target_type='CAFE' AND action='DEACTIVATE'
                AND before_value #>> '{cafe,status}'='ACTIVE' AND after_value #>> '{cafe,status}'='INACTIVE'
                """, Long.class));
    }

    private long countAudit(String action) {
        return sql.queryForObject("SELECT count(*) FROM admin_audit_logs WHERE admin_id=2 AND target_id=1 AND target_type='CAFE' AND action=?", Long.class, action);
    }

    private List<Long> stored() {
        return sql.queryForList("SELECT cafe_id FROM comparison_items WHERE user_id=1 ORDER BY position", Long.class);
    }

    private List<String> visible() {
        return comparison.list("1").items().stream().map(item -> item.cafeId()).toList();
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException(name + " must be set");
        return value;
    }
}
