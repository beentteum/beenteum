package com.beentteum.admin.service;

import com.beentteum.admin.repository.*;
import com.beentteum.audit.AuditAction;
import com.beentteum.audit.repository.AuditLogRepository;
import com.beentteum.audit.service.AuditLogService;
import com.beentteum.admin.validation.*;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Real PostgreSQL and Spring JDBC transactions; initial access check is mocked. */
@Tag("db")
class AdminCafeServicePostgisTest {
    private static final String DB = "beentteum_admin_cafe_test";
    private final JsonMapper mapper = JsonMapper.builder().build();
    private AnnotationConfigApplicationContext context;
    private ValidatorFactory factory;
    private JdbcTemplate jdbc;
    private AdminCafeService service;
    private FailingAuditRepository audit;
    private String prefix;
    private Long adminId;

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement(proxyTargetClass = true)
    static class TxConfig {}

    static class FailingAuditRepository extends AdminCafeAuditRepository {
        private boolean fail;
        FailingAuditRepository(NamedParameterJdbcTemplate jdbc) { super(jdbc, new AuditLogService(new AuditLogRepository(jdbc), JsonMapper.builder().build()),
                    JsonMapper.builder().build()); }
        void failNext() { fail = true; }
        @Override
        public void insertLog(long adminId, long cafeId, AuditAction action, String before, String after) {
            super.insertLog(adminId, cafeId, action, before, after);
            if (fail) {
                fail = false;
                throw new IllegalStateException("Injected audit failure");
            }
        }
    }

    @BeforeEach
    void setUp() {
        String password = System.getenv("ADMIN_CAFE_TEST_DB_PASSWORD");
        assertNotNull(password, "Set ADMIN_CAFE_TEST_DB_PASSWORD first");
        assertFalse(password.isBlank());
        var ds = new DriverManagerDataSource("jdbc:postgresql://localhost:5432/" + DB, "postgres", password);
        jdbc = new JdbcTemplate(ds);
        assertEquals(DB, jdbc.queryForObject("SELECT current_database()", String.class));
        prefix = "SvcTest-" + UUID.randomUUID() + "-";
        adminId = jdbc.queryForObject("""
                INSERT INTO users(email,password_hash,role,status)
                VALUES (?, 'test-only', 'ADMIN', 'ACTIVE') RETURNING user_id
                """, Long.class, prefix + "admin@example.com");
        var named = new NamedParameterJdbcTemplate(ds);
        var access = mock(AdminCafeAccessValidator.class);
        when(access.validateAdmin(adminId.toString())).thenReturn(adminId);
        factory = Validation.buildDefaultValidatorFactory();
        var validator = new AdminCafeValidator();
        var patchValidator = new AdminCafePatchValidator();
        var createValidator = new AdminCafeCreateValidator(patchValidator, validator, factory.getValidator(), mapper);
        var merger = new AdminCafePatchMerger(patchValidator, validator, factory.getValidator());
        audit = new FailingAuditRepository(named);
        context = new AnnotationConfigApplicationContext();
        context.register(TxConfig.class);
        context.registerBean("transactionManager", DataSourceTransactionManager.class, () -> new DataSourceTransactionManager(ds));
        context.registerBean(AdminCafeRepository.class, () -> new AdminCafeRepository(named, mapper));
        context.registerBean(AdminCafeAccessValidator.class, () -> access);
        context.registerBean(AdminCafeCreateValidator.class, () -> createValidator);
        context.registerBean(AdminCafePatchMerger.class, () -> merger);
        context.registerBean(AdminCafeWriteAccessValidator.class, () -> new AdminCafeWriteAccessValidator(access, named));
        context.registerBean(AdminCafeAuditRepository.class, () -> audit);
        context.registerBean(AdminCafeService.class);
        context.refresh();
        service = context.getBean(AdminCafeService.class);
    }

    @AfterEach
    void tearDown() {
        try {
            if (adminId != null && prefix != null) {
                jdbc.update("DELETE FROM admin_audit_logs WHERE admin_id=?", adminId);
                jdbc.update("DELETE FROM cafe_images WHERE cafe_id IN (SELECT cafe_id FROM cafes WHERE name LIKE ?)", prefix + "%");
                jdbc.update("DELETE FROM cafe_space_info WHERE cafe_id IN (SELECT cafe_id FROM cafes WHERE name LIKE ?)", prefix + "%");
                jdbc.update("DELETE FROM cafes WHERE name LIKE ?", prefix + "%");
                jdbc.update("DELETE FROM users WHERE user_id=?", adminId);
            }
        } finally {
            if (context != null) context.close();
            if (factory != null) factory.close();
        }
    }

    private long create() {
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
        var body = mapper.readTree("""
                {"name":"%sCafe","address":"서울특별시 성동구 행당동",
                 "location":{"lat":37.561,"lng":127.037},
                 "spaceInfo":{"seatCount":48,"outletType":"PARTIAL","wifiType":"NONE"}}
                """.formatted(prefix));
        return Long.parseLong(service.createCafe(adminId.toString(), body).cafeId());
    }

    private long count(String sql, Object... args) { return jdbc.queryForObject(sql, Long.class, args); }
    private long logs(long id) { return count("SELECT count(*) FROM admin_audit_logs WHERE admin_id=? AND target_id=? AND target_type='CAFE'", adminId, id); }
    private String status(long id) { return jdbc.queryForObject("SELECT status FROM cafes WHERE cafe_id=?", String.class, id); }
    private String name(long id) { return jdbc.queryForObject("SELECT name FROM cafes WHERE cafe_id=?", String.class, id); }

    @Test
    void createCommitsCafeSpaceAndAudit() {
        long id = create();
        assertEquals("ACTIVE", status(id));
        assertEquals(1, count("SELECT count(*) FROM cafe_space_info WHERE cafe_id=? AND updated_by=? AND outlet_available IS TRUE AND wifi_available IS FALSE", id, adminId));
        assertEquals(1, count("""
                SELECT count(*) FROM admin_audit_logs WHERE admin_id=? AND target_id=?
                AND action='CREATE' AND before_value IS NULL
                AND after_value #>> '{cafe,status}' = 'ACTIVE'
                """, adminId, id));
    }

    @Test
    void updateCommitsAndPreservesLegacyBoolean() {
        long id = create();
        jdbc.update("UPDATE cafe_space_info SET outlet_type=NULL WHERE cafe_id=?", id);
        service.updateCafe(adminId.toString(), id, mapper.readTree("{\"spaceInfo\":{\"seatCount\":50}}"));
        assertEquals(1, count("SELECT count(*) FROM cafe_space_info WHERE cafe_id=? AND seat_count=50 AND outlet_type IS NULL AND outlet_available IS TRUE", id));
        assertEquals(1, count("""
                SELECT count(*) FROM admin_audit_logs WHERE admin_id=? AND target_id=? AND action='UPDATE'
                AND before_value #>> '{spaceInfo,seat_count}' = '48'
                AND after_value #>> '{spaceInfo,seat_count}' = '50'
                """, adminId, id));
        service.updateCafe(adminId.toString(), id, mapper.readTree("{\"spaceInfo\":{\"outletType\":null}}"));
        assertEquals(1, count("SELECT count(*) FROM cafe_space_info WHERE cafe_id=? AND outlet_type IS NULL AND outlet_available IS NULL", id));
    }

    @Test
    void deleteCommitsInactiveSnapshotAndPreservesSpace() {
        long id = create();
        service.deleteCafe(adminId.toString(), id);
        assertEquals("INACTIVE", status(id));
        assertEquals(1, count("SELECT count(*) FROM cafe_space_info WHERE cafe_id=?", id));
        assertEquals(1, count("""
                SELECT count(*) FROM admin_audit_logs WHERE admin_id=? AND target_id=? AND action='DEACTIVATE'
                AND before_value #>> '{cafe,status}' = 'ACTIVE'
                AND after_value #>> '{cafe,status}' = 'INACTIVE'
                """, adminId, id));
        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.getCafeDetail(adminId.toString(), id)).getErrorCode());
    }

    @Test
    void createRollsBackWhenAuditFailsAfterInsert() {
        audit.failNext();
        assertThrows(IllegalStateException.class, this::create);
        assertEquals(0, count("SELECT count(*) FROM cafes WHERE name LIKE ?", prefix + "%"));
        assertEquals(0, count("SELECT count(*) FROM cafe_space_info WHERE updated_by=?", adminId));
        assertEquals(0, count("SELECT count(*) FROM admin_audit_logs WHERE admin_id=?", adminId));
    }

    @Test
    void updateRollsBackWhenAuditFailsAfterInsert() {
        long id = create();
        String old = name(id);
        audit.failNext();
        assertThrows(IllegalStateException.class, () -> service.updateCafe(adminId.toString(), id,
                mapper.readTree("{\"name\":\"" + prefix + "Changed\",\"spaceInfo\":{\"seatCount\":60}}")));
        assertEquals(old, name(id));
        assertEquals(1, count("SELECT count(*) FROM cafe_space_info WHERE cafe_id=? AND seat_count=48", id));
        assertEquals(1, logs(id));
    }

    @Test
    void deleteRollsBackWhenAuditFailsAfterInsert() {
        long id = create();
        audit.failNext();
        assertThrows(IllegalStateException.class, () -> service.deleteCafe(adminId.toString(), id));
        assertEquals("ACTIVE", status(id));
        assertEquals(1, logs(id));
    }

    @Test
    void lockedDatabaseRoleIsRechecked() {
        jdbc.update("UPDATE users SET role='USER' WHERE user_id=?", adminId);
        assertEquals(ErrorCode.ACCESS_DENIED, assertThrows(BusinessException.class, this::create).getErrorCode());
        assertEquals(0, count("SELECT count(*) FROM cafes WHERE name LIKE ?", prefix + "%"));
        assertEquals(0, count("SELECT count(*) FROM admin_audit_logs WHERE admin_id=?", adminId));
    }
}
