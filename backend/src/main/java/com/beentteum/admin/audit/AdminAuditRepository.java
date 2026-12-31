package com.beentteum.admin.audit;

import com.beentteum.admin.audit.AdminAuditDtos.Item;
import com.beentteum.admin.audit.AdminAuditDtos.Option;
import com.beentteum.admin.audit.AdminAuditDtos.Search;
import com.beentteum.admin.audit.AdminAuditDtos.Summary;
import com.beentteum.admin.audit.AdminAuditDtos.Type;
import com.beentteum.admin.report.dto.AdminReportDtos;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class AdminAuditRepository {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    // 제보 이력은 제보의 카페를, 카페 이력은 대상 카페를 붙인다
    private static final String FROM = """
             FROM admin_audit_logs a
             JOIN users u ON u.user_id = a.admin_id
             LEFT JOIN reports r ON a.target_type = 'REPORT' AND r.report_id = a.target_id
             LEFT JOIN cafes c ON c.cafe_id =
                 CASE WHEN a.target_type = 'REPORT' THEN r.cafe_id ELSE a.target_id END
            """;
    private static final String ADMIN_NAME = "COALESCE(u.nickname, '관리자 #' || u.user_id)";

    private final NamedParameterJdbcTemplate jdbc;
    private final JsonMapper jsonMapper;

    public AdminAuditRepository(NamedParameterJdbcTemplate jdbc, JsonMapper jsonMapper) {
        this.jdbc = jdbc;
        this.jsonMapper = jsonMapper;
    }

    public List<Item> find(Search search) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = where(search, params);
        params.addValue("limit", search.size()).addValue("offset", (long) search.page() * search.size());
        return jdbc.query("SELECT a.log_id, a.changed_at, a.target_type, a.target_id, a.action,"
                        + " a.before_value::text AS before_value, a.after_value::text AS after_value,"
                        + " r.reported_at, c.name AS cafe_name, " + ADMIN_NAME + " AS admin_name" + FROM + where
                        + "" + (search.sort() == AdminAuditDtos.Sort.OLDEST
                        ? " ORDER BY a.changed_at ASC, a.log_id ASC"
                        : " ORDER BY a.changed_at DESC, a.log_id DESC")
                        + " LIMIT :limit OFFSET :offset",
                params, (row, n) -> item(row));
    }

    public long count(Search search) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = where(search, params);
        return jdbc.queryForObject("SELECT COUNT(*)" + FROM + where, params, Long.class);
    }

    /** 현황 카드는 조회 기간만 적용한다 */
    public Summary summary(Search search) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        StringBuilder where = new StringBuilder(" WHERE TRUE");
        period(search, params, where);
        return jdbc.queryForObject("""
                        SELECT COUNT(*) AS total,
                               COUNT(*) FILTER (WHERE a.target_type IN ('CAFE', 'CAFE_SPACE_INFO')) AS cafe_info,
                               COUNT(*) FILTER (WHERE a.target_type = 'REPORT') AS report,
                               MAX(a.changed_at) AS last_changed_at
                        FROM admin_audit_logs a
                        """ + where, params,
                (row, n) -> new Summary(row.getLong("total"), row.getLong("cafe_info"), row.getLong("report"),
                        instant(row, "last_changed_at")));
    }

    public List<Option> cafeOptions() {
        return options("SELECT DISTINCT c.cafe_id AS id, c.name AS name" + FROM
                + " WHERE c.cafe_id IS NOT NULL ORDER BY name");
    }

    public List<Option> adminOptions() {
        return options("SELECT DISTINCT u.user_id AS id, " + ADMIN_NAME + " AS name" + FROM + " ORDER BY name");
    }

    private List<Option> options(String sql) {
        return jdbc.query(sql, Map.of(), (row, n) -> new Option(row.getString("id"), row.getString("name")));
    }

    private String where(Search search, MapSqlParameterSource params) {
        StringBuilder where = new StringBuilder(" WHERE TRUE");
        period(search, params, where);
        if (search.type() == Type.REPORT) {
            where.append(" AND a.target_type = 'REPORT'");
        } else if (search.type() == Type.CAFE_INFO) {
            where.append(" AND a.target_type IN ('CAFE', 'CAFE_SPACE_INFO')");
        }
        if (search.cafeId() != null) {
            where.append(" AND c.cafe_id = :cafeId");
            params.addValue("cafeId", search.cafeId());
        }
        if (search.adminId() != null) {
            where.append(" AND a.admin_id = :adminId");
            params.addValue("adminId", search.adminId());
        }
        if (!search.q().isEmpty()) {
            where.append(" AND (c.name ILIKE :q ESCAPE '!' OR a.before_value::text ILIKE :q ESCAPE '!'"
                    + " OR a.after_value::text ILIKE :q ESCAPE '!')");
            String escaped = search.q().replace("!", "!!").replace("%", "!%").replace("_", "!_");
            params.addValue("q", "%" + escaped + "%");
        }
        return where.toString();
    }

    private void period(Search search, MapSqlParameterSource params, StringBuilder where) {
        if (search.from() != null) {
            where.append(" AND a.changed_at >= :from");
            params.addValue("from", search.from().atStartOfDay(KST).toOffsetDateTime());
        }
        if (search.to() != null) {
            where.append(" AND a.changed_at < :to");
            params.addValue("to", search.to().plusDays(1).atStartOfDay(KST).toOffsetDateTime());
        }
    }

    private Item item(ResultSet row) throws SQLException {
        String type = row.getString("target_type");
        long targetId = row.getLong("target_id");
        Instant reportedAt = instant(row, "reported_at");
        String code = "REPORT".equals(type) && reportedAt != null
                ? AdminReportDtos.reportCode(reportedAt, targetId)
                : "CAFE-%04d".formatted(targetId);
        return new Item(row.getString("log_id"), instant(row, "changed_at"), row.getString("admin_name"), type,
                row.getString("cafe_name"), code, row.getString("action"),
                json(row.getString("before_value")), json(row.getString("after_value")));
    }

    private JsonNode json(String value) {
        return value == null ? null : jsonMapper.readTree(value);
    }

    private Instant instant(ResultSet row, String column) throws SQLException {
        OffsetDateTime value = row.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
