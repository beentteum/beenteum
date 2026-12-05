package com.beentteum.fieldauth.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 현장 인증(QR + GPS) 관련 DB 접근.
 * <p>
 * 사용 테이블: users, qr_codes, cafes, field_auth_sessions, reports (V1__init_schema.sql)
 * <br>
 * 세션의 "사용 완료" 여부는 reports.session_id(UNIQUE) 에 해당 세션의 제보가 있는지로 판단한다.
 */
@Repository
public class FieldAuthRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public FieldAuthRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 회원 상태 조회. JWT 검증은 DB 를 보지 않으므로 탈퇴/정지 회원을 여기서 걸러낸다. */
    public Optional<String> findUserStatus(long userId) {
        String sql = "SELECT status FROM users WHERE user_id = :userId";
        return jdbc.queryForList(sql, new MapSqlParameterSource("userId", userId), String.class)
                .stream().findFirst();
    }

    /**
     * 회원 상태를 조회하면서 users 행에 잠금(FOR UPDATE)을 건다. 트랜잭션 안에서만 의미가 있다.
     * 같은 회원의 현장 인증 요청은 이 잠금으로 한 번에 하나씩 처리되어 유효한 세션이 중복 생성되지 않는다.
     */
    public Optional<String> lockUserAndFindStatus(long userId) {
        String sql = "SELECT status FROM users WHERE user_id = :userId FOR UPDATE";
        return jdbc.queryForList(sql, new MapSqlParameterSource("userId", userId), String.class)
                .stream().findFirst();
    }

    /** QR 토큰으로 카페를 찾고, 전달받은 좌표와 카페 사이 거리(m)를 함께 계산한다. 좌표는 저장하지 않는다. */
    public Optional<QrTarget> findQrTarget(String qrToken, double latitude, double longitude) {
        String sql = """
                SELECT q.cafe_id, c.name, q.status AS qr_status, c.status AS cafe_status,
                       CASE WHEN c.location IS NULL THEN NULL
                            ELSE ST_Distance(c.location::geography,
                                    ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography)
                       END AS distance_meters
                FROM qr_codes q
                JOIN cafes c ON c.cafe_id = q.cafe_id
                WHERE q.qr_token = :token
                """;
        var params = new MapSqlParameterSource()
                .addValue("token", qrToken)
                .addValue("lat", latitude)
                .addValue("lng", longitude);
        return jdbc.query(sql, params, (row, n) -> new QrTarget(
                        row.getLong("cafe_id"),
                        row.getString("name"),
                        row.getString("qr_status"),
                        row.getString("cafe_status"),
                        row.getObject("distance_meters", Double.class)))
                .stream().findFirst();
    }

    /** 같은 회원이 같은 카페에 남긴 가장 최근 제보 시각 (60분 제한 판단용). */
    public Optional<Instant> findLatestReportAt(long userId, long cafeId) {
        String sql = """
                SELECT MAX(reported_at) AS latest
                FROM reports
                WHERE user_id = :userId AND cafe_id = :cafeId
                """;
        var params = new MapSqlParameterSource("userId", userId).addValue("cafeId", cafeId);
        OffsetDateTime latest = jdbc.queryForObject(sql, params,
                (row, n) -> row.getObject("latest", OffsetDateTime.class));
        return Optional.ofNullable(latest).map(OffsetDateTime::toInstant);
    }

    /** 아직 제보에 사용되지 않은 ACTIVE 세션 중 가장 최근 것. 만료/카페 상태는 Service 에서 판단한다. */
    public Optional<SessionRow> findLatestUnusedActiveSession(long userId, long cafeId) {
        String sql = """
                SELECT s.session_id, s.user_id, s.cafe_id, c.name AS cafe_name, c.status AS cafe_status,
                       s.status, s.authenticated_at, FALSE AS used
                FROM field_auth_sessions s
                JOIN cafes c ON c.cafe_id = s.cafe_id
                WHERE s.user_id = :userId AND s.cafe_id = :cafeId AND s.status = 'ACTIVE'
                  AND NOT EXISTS (SELECT 1 FROM reports r WHERE r.session_id = s.session_id)
                ORDER BY s.authenticated_at DESC, s.session_id DESC
                LIMIT 1
                """;
        var params = new MapSqlParameterSource("userId", userId).addValue("cafeId", cafeId);
        return jdbc.query(sql, params, this::mapSession).stream().findFirst();
    }

    /** visitToken(session_id) 으로 세션 조회. 제보 API 에서 검증할 때 사용한다. */
    public Optional<SessionRow> findSession(long sessionId) {
        String sql = """
                SELECT s.session_id, s.user_id, s.cafe_id, c.name AS cafe_name, c.status AS cafe_status,
                       s.status, s.authenticated_at,
                       EXISTS (SELECT 1 FROM reports r WHERE r.session_id = s.session_id) AS used
                FROM field_auth_sessions s
                JOIN cafes c ON c.cafe_id = s.cafe_id
                WHERE s.session_id = :sessionId
                """;
        return jdbc.query(sql, new MapSqlParameterSource("sessionId", sessionId), this::mapSession)
                .stream().findFirst();
    }

    /** 같은 카페의 이전 미사용 ACTIVE 세션을 REVOKED 처리한다 (동시에 유효한 세션은 1개). */
    public int revokeUnusedActiveSessions(long userId, long cafeId) {
        String sql = """
                UPDATE field_auth_sessions s
                SET status = 'REVOKED'
                WHERE s.user_id = :userId AND s.cafe_id = :cafeId AND s.status = 'ACTIVE'
                  AND NOT EXISTS (SELECT 1 FROM reports r WHERE r.session_id = s.session_id)
                """;
        return jdbc.update(sql, new MapSqlParameterSource("userId", userId).addValue("cafeId", cafeId));
    }

    /** QR + 위치 인증을 모두 통과한 세션을 저장한다. */
    public SessionRow insertSession(long userId, long cafeId, String cafeName, Instant authenticatedAt) {
        String sql = """
                INSERT INTO field_auth_sessions
                    (user_id, cafe_id, qr_verified, location_verified, authenticated_at, status)
                VALUES (:userId, :cafeId, TRUE, TRUE, :authenticatedAt, 'ACTIVE')
                RETURNING session_id
                """;
        var params = new MapSqlParameterSource("userId", userId)
                .addValue("cafeId", cafeId)
                .addValue("authenticatedAt", OffsetDateTime.ofInstant(authenticatedAt, ZoneOffset.UTC));
        Long sessionId = jdbc.queryForObject(sql, params, Long.class);
        return new SessionRow(sessionId, userId, cafeId, cafeName, "ACTIVE", "ACTIVE", authenticatedAt, false);
    }

    private SessionRow mapSession(ResultSet row, int rowNumber) throws SQLException {
        return new SessionRow(
                row.getLong("session_id"),
                row.getLong("user_id"),
                row.getLong("cafe_id"),
                row.getString("cafe_name"),
                row.getString("cafe_status"),
                row.getString("status"),
                row.getObject("authenticated_at", OffsetDateTime.class).toInstant(),
                row.getBoolean("used"));
    }

    public record QrTarget(long cafeId, String cafeName, String qrStatus, String cafeStatus, Double distanceMeters) {
    }

    public record SessionRow(long sessionId, long userId, long cafeId, String cafeName, String cafeStatus,
                             String status, Instant authenticatedAt, boolean used) {
    }
}
