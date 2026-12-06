package com.beentteum.fieldauth.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import com.beentteum.fieldauth.dto.FieldAuthRequest;
import com.beentteum.fieldauth.dto.FieldAuthResponse;
import com.beentteum.fieldauth.service.FieldAuthService;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 실제 PostgreSQL/PostGIS 에서 현장 인증 동작 확인.
 * <p>
 * 실행: FIELD_AUTH_TEST_DB_URL(필수), FIELD_AUTH_TEST_DB_USER, FIELD_AUTH_TEST_DB_PASSWORD 설정 후
 * {@code ./gradlew fieldAuthPostgisTest}. 테스트마다 임시 스키마를 만들고 끝나면 삭제한다.
 * 동시 요청 테스트는 여러 커넥션이 커밋된 데이터를 봐야 하므로 롤백 대신 스키마 삭제로 정리한다.
 */
@Tag("db")
class FieldAuthPostgisTest {

    private static final double LAT = 37.5446;
    private static final double LNG = 127.0557;
    /** 위도 0.0005도 ≈ 55m (반경 안), 0.0015도 ≈ 167m (반경 밖) */
    private static final double NEAR_LAT = LAT + 0.0005;
    private static final double FAR_LAT = LAT + 0.0015;

    private String url;
    private String user;
    private String password;
    private String schema;
    private NamedParameterJdbcTemplate jdbc;
    private FieldAuthService service;
    private String userId;
    private long cafeId;

    @BeforeEach
    void createIsolatedSchema() throws Exception {
        url = System.getenv("FIELD_AUTH_TEST_DB_URL");
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("FIELD_AUTH_TEST_DB_URL must point to a dedicated PostgreSQL/PostGIS test database");
        }
        user = System.getenv("FIELD_AUTH_TEST_DB_USER");
        password = System.getenv("FIELD_AUTH_TEST_DB_PASSWORD");
        schema = "field_auth_" + UUID.randomUUID().toString().replace("-", "");

        try (Connection connection = DriverManager.getConnection(url, user, password)) {
            connection.setAutoCommit(true);
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE SCHEMA " + schema);
                statement.execute("SET search_path TO " + schema + ", public");
            }
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/migration/V1__init_schema.sql"));
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/migration/V2__add_auth_profile_and_consents.sql"));
        }

        String schemaUrl = url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema + ",public";
        var dataSource = new DriverManagerDataSource(schemaUrl, user, password);
        jdbc = new NamedParameterJdbcTemplate(dataSource);
        service = new FieldAuthService(new FieldAuthRepository(jdbc),
                new TransactionTemplate(new DataSourceTransactionManager(dataSource)), Clock.systemUTC());

        userId = Long.toString(jdbc.queryForObject(
                "INSERT INTO users (email, password_hash) VALUES ('qr@test.com', 'x') RETURNING user_id",
                new MapSqlParameterSource(), Long.class));
        cafeId = insertCafe("QR 테스트 카페", "ACTIVE");
        insertQr(cafeId, "QR-ACTIVE", "ACTIVE");
        insertQr(cafeId, "QR-REVOKED", "REVOKED");
    }

    @AfterEach
    void dropSchema() throws Exception {
        if (schema == null) {
            return;
        }
        try (Connection connection = DriverManager.getConnection(url, user, password);
             var statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    @Test
    void 실제_PostGIS_거리로_반경_100m를_판정한다() {
        FieldAuthResponse response = service.authenticate(userId, new FieldAuthRequest("QR-ACTIVE", NEAR_LAT, LNG));
        assertThat(response.distanceMeters()).isBetween(50L, 60L);

        assertThatThrownBy(() -> service.authenticate(userId, new FieldAuthRequest("QR-ACTIVE", FAR_LAT, LNG)))
                .isInstanceOfSatisfying(BusinessException.class, error -> {
                    assertThat(error.getErrorCode()).isEqualTo(ErrorCode.LOCATION_OUT_OF_RANGE);
                    assertThat(error.getMessage()).contains("16");
                });
        expectError(() -> service.authenticate(userId, new FieldAuthRequest("QR-REVOKED", LAT, LNG)), ErrorCode.INVALID_QR_CODE);
        expectError(() -> service.authenticate(userId, new FieldAuthRequest("NO-SUCH-QR", LAT, LNG)), ErrorCode.INVALID_QR_CODE);
    }

    @Test
    void 인증하면_세션이_저장되고_조회_검증에_사용된다() {
        FieldAuthResponse response = service.authenticate(userId, new FieldAuthRequest("QR-ACTIVE", LAT, LNG));

        var row = jdbc.queryForMap("SELECT status, qr_verified, location_verified FROM field_auth_sessions WHERE session_id = :id",
                new MapSqlParameterSource("id", Long.parseLong(response.visitToken())));
        assertThat(row).containsEntry("status", "ACTIVE")
                .containsEntry("qr_verified", true)
                .containsEntry("location_verified", true);

        assertThat(service.findCurrent(userId, Long.toString(cafeId)).visitToken()).isEqualTo(response.visitToken());
        assertThat(service.verifyVisitToken(userId, response.visitToken(), cafeId))
                .isEqualTo(Long.parseLong(response.visitToken()));
    }

    @Test
    void 재인증하면_이전_미사용_세션은_REVOKED되고_최신_세션만_유효하다() {
        String first = service.authenticate(userId, new FieldAuthRequest("QR-ACTIVE", LAT, LNG)).visitToken();
        String second = service.authenticate(userId, new FieldAuthRequest("QR-ACTIVE", LAT, LNG)).visitToken();

        assertThat(sessionStatus(first)).isEqualTo("REVOKED");
        assertThat(sessionStatus(second)).isEqualTo("ACTIVE");
        assertThat(service.findCurrent(userId, Long.toString(cafeId)).visitToken()).isEqualTo(second);
        expectError(() -> service.verifyVisitToken(userId, first, cafeId), ErrorCode.FIELD_AUTH_REQUIRED);
    }

    @Test
    void 제보에_사용된_세션은_재사용할_수_없고_60분_동안_재인증도_막힌다() {
        String token = service.authenticate(userId, new FieldAuthRequest("QR-ACTIVE", LAT, LNG)).visitToken();
        jdbc.update("INSERT INTO reports (session_id, user_id, cafe_id, congestion) VALUES (:s, :u, :c, 'LOW')",
                new MapSqlParameterSource("s", Long.parseLong(token)).addValue("u", Long.parseLong(userId)).addValue("c", cafeId));

        expectError(() -> service.verifyVisitToken(userId, token, cafeId), ErrorCode.FIELD_AUTH_REQUIRED);
        assertThat(service.findCurrent(userId, Long.toString(cafeId))).isNull();
        expectError(() -> service.authenticate(userId, new FieldAuthRequest("QR-ACTIVE", LAT, LNG)), ErrorCode.REPORT_COOLDOWN);
    }

    @Test
    void 카페가_비활성화되면_기존_인증도_조회_검증할_수_없다() {
        String token = service.authenticate(userId, new FieldAuthRequest("QR-ACTIVE", LAT, LNG)).visitToken();
        jdbc.update("UPDATE cafes SET status = 'INACTIVE' WHERE cafe_id = :c", new MapSqlParameterSource("c", cafeId));

        assertThat(service.findCurrent(userId, Long.toString(cafeId))).isNull();
        expectError(() -> service.verifyVisitToken(userId, token, cafeId), ErrorCode.FIELD_AUTH_REQUIRED);
        expectError(() -> service.authenticate(userId, new FieldAuthRequest("QR-ACTIVE", LAT, LNG)), ErrorCode.INVALID_QR_CODE);
    }

    @Test
    void 비활성_회원은_인증_조회_검증_모두_할_수_없다() {
        String token = service.authenticate(userId, new FieldAuthRequest("QR-ACTIVE", LAT, LNG)).visitToken();
        jdbc.update("UPDATE users SET status = 'INACTIVE' WHERE user_id = :u",
                new MapSqlParameterSource("u", Long.parseLong(userId)));

        expectError(() -> service.authenticate(userId, new FieldAuthRequest("QR-ACTIVE", LAT, LNG)), ErrorCode.UNAUTHORIZED);
        expectError(() -> service.findCurrent(userId, Long.toString(cafeId)), ErrorCode.UNAUTHORIZED);
        expectError(() -> service.verifyVisitToken(userId, token, cafeId), ErrorCode.UNAUTHORIZED);
        expectError(() -> service.authenticate("999999", new FieldAuthRequest("QR-ACTIVE", LAT, LNG)), ErrorCode.UNAUTHORIZED);
    }

    @Test
    void 동시에_여러_번_인증해도_유효한_세션은_1개만_남는다() throws Exception {
        int requests = 8;
        ExecutorService pool = Executors.newFixedThreadPool(requests);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> results = new ArrayList<>();
        try {
            for (int i = 0; i < requests; i++) {
                Callable<String> call = () -> {
                    start.await();
                    return service.authenticate(userId, new FieldAuthRequest("QR-ACTIVE", LAT, LNG)).visitToken();
                };
                results.add(pool.submit(call));
            }
            start.countDown();
            for (Future<String> result : results) {
                assertThat(result.get(30, TimeUnit.SECONDS)).isNotBlank();
            }
        } finally {
            pool.shutdownNow();
        }

        var params = new MapSqlParameterSource("u", Long.parseLong(userId)).addValue("c", cafeId);
        Integer active = jdbc.queryForObject(
                "SELECT COUNT(*) FROM field_auth_sessions WHERE user_id = :u AND cafe_id = :c AND status = 'ACTIVE'",
                params, Integer.class);
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM field_auth_sessions WHERE user_id = :u AND cafe_id = :c", params, Integer.class);
        assertThat(active).isEqualTo(1);
        assertThat(total).isEqualTo(requests);
        assertThat(service.findCurrent(userId, Long.toString(cafeId))).isNotNull();
    }

    private long insertCafe(String name, String status) {
        return jdbc.queryForObject("""
                INSERT INTO cafes (name, location, status)
                VALUES (:name, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326), :status)
                RETURNING cafe_id
                """, new MapSqlParameterSource("name", name).addValue("lng", LNG).addValue("lat", LAT)
                .addValue("status", status), Long.class);
    }

    private void insertQr(long cafe, String token, String status) {
        jdbc.update("INSERT INTO qr_codes (cafe_id, qr_token, status) VALUES (:c, :t, :s)",
                new MapSqlParameterSource("c", cafe).addValue("t", token).addValue("s", status));
    }

    private String sessionStatus(String token) {
        return jdbc.queryForObject("SELECT status FROM field_auth_sessions WHERE session_id = :id",
                new MapSqlParameterSource("id", Long.parseLong(token)), String.class);
    }

    private void expectError(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo(code));
    }
}
