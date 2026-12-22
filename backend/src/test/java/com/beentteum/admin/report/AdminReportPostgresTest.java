package com.beentteum.admin.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.beentteum.admin.report.dto.AdminReportDtos.Item;
import com.beentteum.admin.report.dto.AdminReportDtos.ReportStatus;
import com.beentteum.admin.report.dto.AdminReportDtos.Search;
import com.beentteum.admin.report.repository.AdminReportRepository;
import com.beentteum.audit.repository.AuditLogRepository;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/** 마이그레이션이 적용된 DB 에서 SQL 을 확인한다. 모든 데이터는 테스트 끝에 rollback 한다. */
@Tag("db")
class AdminReportPostgresTest {

    // 실제 데이터와 겹치지 않는 과거 날짜
    private static final LocalDate DAY = LocalDate.of(2001, 1, 2);

    private final String tag = "qa-" + UUID.randomUUID();
    private SingleConnectionDataSource dataSource;
    private NamedParameterJdbcTemplate jdbc;
    private AdminReportRepository repository;

    private long adminId;
    private long pendingId;
    private long validId;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new SingleConnectionDataSource(System.getenv("DB_URL"), System.getenv("DB_USERNAME"),
                System.getenv("DB_PASSWORD"), true);
        dataSource.getConnection().setAutoCommit(false);
        jdbc = new NamedParameterJdbcTemplate(dataSource);
        repository = new AdminReportRepository(jdbc);

        adminId = insert("INSERT INTO users (email, password_hash, role) VALUES (:v, 'x', 'ADMIN') RETURNING user_id",
                Map.of("v", tag + "@example.test"));
        // 비활성 카페의 제보도 관리자에게 보여야 한다
        long cafeId = insert("INSERT INTO cafes (name, status) VALUES (:v, 'INACTIVE') RETURNING cafe_id",
                Map.of("v", tag));
        pendingId = report(cafeId, "PENDING", "NORMAL", "2001-01-02T10:00:00+09:00");
        validId = report(cafeId, "VALID", "HIGH", "2001-01-02T11:00:00+09:00");
    }

    @AfterEach
    void rollback() throws Exception {
        dataSource.getConnection().rollback();
        dataSource.destroy();
    }

    @Test
    void listIsNewestFirstWithSummary() {
        Search search = search(null);

        assertThat(repository.find(search, null)).extracting(Item::reportId)
                .containsExactly(String.valueOf(validId), String.valueOf(pendingId));
        assertThat(repository.count(search, null)).isEqualTo(2);
        assertThat(repository.summary(search).total()).isEqualTo(2);
        assertThat(repository.summary(search).pending()).isEqualTo(1);
    }

    @Test
    void statusFilterReturnsOnlyThatStatus() {
        assertThat(repository.find(search(ReportStatus.PENDING), null)).extracting(Item::reportId)
                .containsExactly(String.valueOf(pendingId));
        // 현황 카드는 상태 필터와 무관하게 기간 전체
        assertThat(repository.summary(search(ReportStatus.PENDING)).total()).isEqualTo(2);
    }

    @Test
    void detailHasFieldAuthAndCode() {
        var detail = repository.findDetail(pendingId).orElseThrow();

        assertThat(detail.qrVerified()).isTrue();
        assertThat(detail.locationVerified()).isTrue();
        assertThat(detail.aggregated()).isFalse();
        assertThat(detail.report().reportCode()).isEqualTo("RPT-20010102-%04d".formatted(pendingId));
    }

    @Test
    void statusUpdateAndAuditInsertWork() {
        assertThat(repository.isActiveAdmin(adminId)).isTrue();
        assertThat(repository.lockStatus(pendingId)).contains("PENDING");

        repository.updateStatus(pendingId, "EXCLUDED");
        new AuditLogRepository(jdbc).insert(adminId, "REPORT", pendingId, "STATUS_CHANGE",
                "{\"status\":\"PENDING\"}", "{\"status\":\"EXCLUDED\"}");

        assertThat(repository.lockStatus(pendingId)).contains("EXCLUDED");
        assertThat(jdbc.queryForObject("SELECT after_value ->> 'status' FROM admin_audit_logs WHERE admin_id = :id",
                Map.of("id", adminId), String.class)).isEqualTo("EXCLUDED");
    }

    @Test
    void listSortsOldestFirstWhenAsked() {
        var latest = repository.find(search(null), null).stream().map(Item::reportId).toList();
        var oldest = new Search(tag, null, DAY, DAY, null, null, null, null,
                com.beentteum.admin.report.dto.AdminReportDtos.Sort.OLDEST);

        assertThat(repository.find(oldest, null)).extracting(Item::reportId)
                .containsExactlyElementsOf(latest.reversed());
    }

    private Search search(ReportStatus status) {
        return new Search(tag, null, DAY, DAY, status, null, null, null, null);
    }

    private long report(long cafeId, String status, String congestion, String at) {
        long sessionId = insert("INSERT INTO field_auth_sessions (user_id, cafe_id, qr_verified, location_verified)"
                + " VALUES (:u, :c, TRUE, TRUE) RETURNING session_id", Map.of("u", adminId, "c", cafeId));
        return insert("INSERT INTO reports (session_id, user_id, cafe_id, congestion, status, reported_at)"
                        + " VALUES (:s, :u, :c, :g, :t, CAST(:at AS timestamptz)) RETURNING report_id",
                Map.of("s", sessionId, "u", adminId, "c", cafeId, "g", congestion, "t", status, "at", at));
    }

    private long insert(String sql, Map<String, ?> params) {
        return jdbc.queryForObject(sql, params, Long.class);
    }
}
