package com.beentteum.admin.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.beentteum.admin.analysis.AdminAnalysisDtos.CafeState;
import com.beentteum.admin.analysis.AdminAnalysisDtos.Search;
import com.beentteum.admin.analysis.AdminAnalysisRepository;
import com.beentteum.admin.analysis.AdminAnalysisService;
import com.beentteum.admin.audit.AdminAuditDtos;
import com.beentteum.admin.audit.AdminAuditRepository;
import com.beentteum.admin.user.AdminUserRepository;
import com.beentteum.audit.repository.AuditLogRepository;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.security.Role;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import tools.jackson.databind.json.JsonMapper;

/** 변경 이력 조회와 혼잡도 분석 SQL 을 마이그레이션된 DB 에서 확인한다. 끝나면 rollback. */
@Tag("db")
class AdminConsolePostgresTest {

    private static final LocalDate DAY = LocalDate.of(2001, 1, 2);

    private final String tag = "qa-" + UUID.randomUUID();
    private SingleConnectionDataSource dataSource;
    private NamedParameterJdbcTemplate jdbc;
    private long adminId;
    private long cafeId;
    private long reportId;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new SingleConnectionDataSource(System.getenv("DB_URL"), System.getenv("DB_USERNAME"),
                System.getenv("DB_PASSWORD"), true);
        dataSource.getConnection().setAutoCommit(false);
        jdbc = new NamedParameterJdbcTemplate(dataSource);
        adminId = insert("INSERT INTO users (email, password_hash, role) VALUES (:v, 'x', 'ADMIN') RETURNING user_id",
                Map.of("v", tag + "@example.test"));
        cafeId = insert("INSERT INTO cafes (name) VALUES (:v) RETURNING cafe_id", Map.of("v", tag));
        long sessionId = insert("INSERT INTO field_auth_sessions (user_id, cafe_id) VALUES (:u, :c)"
                + " RETURNING session_id", Map.of("u", adminId, "c", cafeId));
        reportId = insert("INSERT INTO reports (session_id, user_id, cafe_id, congestion, reported_at)"
                        + " VALUES (:s, :u, :c, 'HIGH', CAST('2001-01-02T13:50:00+09:00' AS timestamptz))"
                        + " RETURNING report_id",
                Map.of("s", sessionId, "u", adminId, "c", cafeId));
    }

    @AfterEach
    void rollback() throws Exception {
        dataSource.getConnection().rollback();
        dataSource.destroy();
    }

    @Test
    void auditListJoinsReportCafeAndFilters() {
        new AuditLogRepository(jdbc).insert(adminId, "REPORT", reportId, "STATUS_CHANGE",
                "{\"status\":\"PENDING\"}", "{\"status\":\"VALID\"}");
        AdminAuditRepository repository = new AdminAuditRepository(jdbc, JsonMapper.builder().build());
        var search = new AdminAuditDtos.Search(AdminAuditDtos.Type.REPORT, cafeId, adminId, null, null, tag,
                null, null, null);

        var items = repository.find(search);

        assertThat(items).hasSize(1);
        assertThat(items.getFirst().targetName()).isEqualTo(tag);
        assertThat(items.getFirst().targetCode()).isEqualTo("RPT-20010102-%04d".formatted(reportId));
        assertThat(items.getFirst().after().get("status").asString()).isEqualTo("VALID");
        assertThat(repository.count(search)).isEqualTo(1);
        assertThat(repository.summary(search).report()).isPositive();
        assertThat(repository.cafeOptions()).extracting(AdminAuditDtos.Option::name).contains(tag);
        assertThat(repository.adminOptions()).isNotEmpty();
    }

    @Test
    void auditListSortsOldestFirstWhenAsked() {
        var logs = new AuditLogRepository(jdbc);
        logs.insert(adminId, "REPORT", reportId, "STATUS_CHANGE", "{}", "{\"status\":\"EXCLUDED\"}");
        logs.insert(adminId, "REPORT", reportId, "STATUS_CHANGE", "{}", "{\"status\":\"VALID\"}");
        AdminAuditRepository repository = new AdminAuditRepository(jdbc, JsonMapper.builder().build());
        var search = new AdminAuditDtos.Search(null, cafeId, adminId, null, null, tag, null, null,
                AdminAuditDtos.Sort.OLDEST);

        assertThat(repository.find(search)).extracting(item -> item.after().get("status").asString())
                .containsExactly("EXCLUDED", "VALID");
    }

    @Test
    void userListFiltersByRoleAndMasksEmail() {
        AdminUserRepository repository = new AdminUserRepository(jdbc);
        var search = new AdminUserRepository.Search(tag, Role.ADMIN, null, null);

        var items = repository.find(search);

        assertThat(items).hasSize(1);
        assertThat(items.getFirst().email()).isEqualTo("qa***@example.test");
        assertThat(items.getFirst().reportCount()).isEqualTo(1);
        assertThat(repository.count(search)).isEqualTo(1);
        assertThat(repository.count(new AdminUserRepository.Search(tag, Role.USER, null, null))).isZero();
        assertThat(repository.summary().admins()).isPositive();
    }

    @Test
    void analysisShowsCurrentLevelAtReferenceTime() {
        var service = new AdminAnalysisService(new AdminAnalysisRepository(jdbc));

        CafeState state = service.cafes(new Search(DAY, 14, tag, null, null, null, null)).items().getFirst();

        assertThat(state.current()).isEqualTo("HIGH");
        assertThat(state.expected()).isNull();
        assertThat(service.cafe(cafeId, new Search(DAY, 14, null, null, null, null, null)).hourly()).hasSize(10);
    }

    @Test
    void analysisRejectsUnknownCafe() {
        var service = new AdminAnalysisService(new AdminAnalysisRepository(jdbc));

        assertThatThrownBy(() -> service.cafe(-1, new Search(DAY, 14, null, null, null, null, null)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void analysisRegionComesFromSigunguColumn() {
        var repository = new AdminAnalysisRepository(jdbc);
        // V4 트리거가 주소에서 sigungu 를 채운다. 분석 지역은 "서울 " 접두어 없는 그 값이다.
        jdbc.update("UPDATE cafes SET status = 'ACTIVE', address = '서울특별시 마포구 월드컵북로 1'"
                + " WHERE cafe_id = :id", Map.of("id", cafeId));
        assertThat(region(repository)).isEqualTo("마포구");

        // 서울 밖 주소는 sigungu 가 비므로 지역이 없다(주소 문자열을 읽던 방식은 "부산광역시 해운대구" 로 돌려줬다)
        jdbc.update("UPDATE cafes SET address = '부산광역시 해운대구 1' WHERE cafe_id = :id", Map.of("id", cafeId));
        assertThat(region(repository)).isNull();
    }

    private String region(AdminAnalysisRepository repository) {
        return repository.activeCafes().stream().filter(c -> c.id() == cafeId).findFirst().orElseThrow().region();
    }

    private long insert(String sql, Map<String, ?> params) {
        return jdbc.queryForObject(sql, params, Long.class);
    }
}
