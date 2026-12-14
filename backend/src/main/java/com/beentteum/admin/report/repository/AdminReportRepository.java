package com.beentteum.admin.report.repository;

import com.beentteum.admin.report.dto.AdminReportDtos;
import com.beentteum.admin.report.dto.AdminReportDtos.Detail;
import com.beentteum.admin.report.dto.AdminReportDtos.Item;
import com.beentteum.admin.report.dto.AdminReportDtos.Search;
import com.beentteum.admin.report.dto.AdminReportDtos.Summary;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** 관리자 화면은 비활성(Soft Delete) 카페의 제보도 보여준다. 그래서 cafes.status 로 거르지 않는다. */
@Repository
public class AdminReportRepository {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private static final String COLUMNS = """
            r.report_id, r.cafe_id, c.name, r.reported_at, r.congestion,
            r.seat_availability, r.noise_level, r.party_size, r.status
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public AdminReportRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** @param reportId 제보 ID 검색값. 없으면 null */
    public List<Item> find(Search search, Long reportId) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = where(search, reportId, params);
        params.addValue("limit", search.size()).addValue("offset", (long) search.page() * search.size());
        return jdbc.query("SELECT " + COLUMNS + " FROM reports r JOIN cafes c ON c.cafe_id = r.cafe_id"
                        + where + order(search) + " LIMIT :limit OFFSET :offset",
                params, (row, n) -> item(row));
    }

    public long count(Search search, Long reportId) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = where(search, reportId, params);
        return jdbc.queryForObject("SELECT COUNT(*) FROM reports r JOIN cafes c ON c.cafe_id = r.cafe_id" + where,
                params, Long.class);
    }

    public Summary summary(Search search) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        StringBuilder where = new StringBuilder(" WHERE TRUE");
        period(search, params, where);
        return jdbc.queryForObject("""
                        SELECT COUNT(*) AS total,
                               COUNT(*) FILTER (WHERE r.status = 'VALID') AS valid,
                               COUNT(*) FILTER (WHERE r.status = 'PENDING') AS pending,
                               COUNT(*) FILTER (WHERE r.status = 'EXCLUDED') AS excluded
                        FROM reports r
                        """ + where, params,
                (row, n) -> new Summary(row.getLong("total"), row.getLong("valid"),
                        row.getLong("pending"), row.getLong("excluded")));
    }

    public Optional<Detail> findDetail(long reportId) {
        return jdbc.query("SELECT " + COLUMNS + """
                        , s.qr_verified, s.location_verified, s.authenticated_at
                        FROM reports r
                        JOIN cafes c ON c.cafe_id = r.cafe_id
                        JOIN field_auth_sessions s ON s.session_id = r.session_id
                        WHERE r.report_id = :reportId
                        """, Map.of("reportId", reportId),
                (row, n) -> new Detail(item(row), "VALID".equals(row.getString("status")),
                        row.getBoolean("qr_verified"), row.getBoolean("location_verified"),
                        instant(row, "authenticated_at"))).stream().findFirst();
    }

    /** 변경 전 상태를 읽으면서 행을 잠근다(동시 변경 시 이력의 전 값이 어긋나지 않게) */
    public Optional<String> lockStatus(long reportId) {
        return jdbc.queryForList("SELECT status FROM reports WHERE report_id = :reportId FOR UPDATE",
                Map.of("reportId", reportId), String.class).stream().findFirst();
    }

    public void updateStatus(long reportId, String status) {
        jdbc.update("UPDATE reports SET status = :status WHERE report_id = :reportId",
                Map.of("status", status, "reportId", reportId));
    }

    public boolean isActiveAdmin(long userId) {
        return jdbc.queryForObject("""
                        SELECT EXISTS(SELECT 1 FROM users
                                      WHERE user_id = :userId AND role = 'ADMIN' AND status = 'ACTIVE')
                        """, Map.of("userId", userId), Boolean.class);
    }

    private String where(Search search, Long reportId, MapSqlParameterSource params) {
        StringBuilder where = new StringBuilder(" WHERE TRUE");
        period(search, params, where);
        if (!search.cafeName().isEmpty()) {
            where.append(" AND c.name ILIKE :cafeName ESCAPE '!'");
            String escaped = search.cafeName().replace("!", "!!").replace("%", "!%").replace("_", "!_");
            params.addValue("cafeName", "%" + escaped + "%");
        }
        if (reportId != null) {
            where.append(" AND r.report_id = :reportId");
            params.addValue("reportId", reportId);
        }
        if (search.status() != null) {
            where.append(" AND r.status = :status");
            params.addValue("status", search.status().name());
        }
        if (search.congestion() != null) {
            where.append(" AND r.congestion = :congestion");
            params.addValue("congestion", search.congestion().name());
        }
        return where.toString();
    }

    private void period(Search search, MapSqlParameterSource params, StringBuilder where) {
        if (search.from() != null) {
            where.append(" AND r.reported_at >= :from");
            params.addValue("from", search.from().atStartOfDay(KST).toOffsetDateTime());
        }
        if (search.to() != null) {
            where.append(" AND r.reported_at < :to");
            params.addValue("to", search.to().plusDays(1).atStartOfDay(KST).toOffsetDateTime());
        }
    }

    private Item item(ResultSet row) throws SQLException {
        long id = row.getLong("report_id");
        Instant reportedAt = instant(row, "reported_at");
        return new Item(Long.toString(id), AdminReportDtos.reportCode(reportedAt, id),
                Long.toString(row.getLong("cafe_id")), row.getString("name"), reportedAt,
                row.getString("congestion"), row.getString("seat_availability"), row.getString("noise_level"),
                row.getString("party_size"), row.getString("status"));
    }

    private Instant instant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }

    private static String order(Search search) {
        return search.sort() == AdminReportDtos.Sort.OLDEST
                ? " ORDER BY r.reported_at ASC, r.report_id ASC"
                : " ORDER BY r.reported_at DESC, r.report_id DESC";
    }
}
