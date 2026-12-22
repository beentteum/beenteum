package com.beentteum.admin.user;

import com.beentteum.common.security.Role;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AdminUserRepository {

    public record Search(
            @Size(max = 100) String q,
            Role role,
            @Min(0) Integer page,
            @Min(1) @Max(100) Integer size
    ) {
        public Search {
            q = q == null ? "" : q.strip();
            page = page == null ? 0 : page;
            size = size == null ? 10 : size;
        }
    }

    /** email 은 가려서 내려준다. 비밀번호 해시와 전화번호는 조회하지 않는다 */
    public record Item(String userId, String nickname, String email, String role, String status,
                       Instant createdAt, long reportCount) {
    }

    public record Summary(long total, long users, long admins, long joinedThisWeek) {
    }

    public record Page(List<Item> items, int page, int size, long totalCount, Summary summary) {
    }

    private final NamedParameterJdbcTemplate jdbc;

    public AdminUserRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Item> find(Search search) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = where(search, params);
        params.addValue("limit", search.size()).addValue("offset", (long) search.page() * search.size());
        return jdbc.query("SELECT u.user_id, u.nickname, u.email, u.role, u.status, u.created_at,"
                        + " (SELECT COUNT(*) FROM reports r WHERE r.user_id = u.user_id) AS report_count"
                        + " FROM users u" + where
                        + " ORDER BY u.created_at DESC, u.user_id DESC LIMIT :limit OFFSET :offset",
                params, (row, n) -> new Item(row.getString("user_id"), row.getString("nickname"),
                        mask(row.getString("email")), row.getString("role"), row.getString("status"),
                        row.getObject("created_at", OffsetDateTime.class).toInstant(), row.getLong("report_count")));
    }

    public long count(Search search) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = where(search, params);
        return jdbc.queryForObject("SELECT COUNT(*) FROM users u" + where, params, Long.class);
    }

    /** 현황 카드는 검색 조건과 무관한 전체 기준 */
    public Summary summary() {
        return jdbc.queryForObject("""
                        SELECT COUNT(*) AS total,
                               COUNT(*) FILTER (WHERE role = 'USER') AS users,
                               COUNT(*) FILTER (WHERE role = 'ADMIN') AS admins,
                               COUNT(*) FILTER (WHERE created_at >= CURRENT_TIMESTAMP - INTERVAL '7 days') AS joined
                        FROM users
                        """, Map.of(),
                (row, n) -> new Summary(row.getLong("total"), row.getLong("users"), row.getLong("admins"),
                        row.getLong("joined")));
    }

    /** ab***@domain */
    static String mask(String email) {
        int at = email.indexOf('@');
        if (at < 0) {
            return "***";
        }
        return email.substring(0, Math.min(2, at)) + "***" + email.substring(at);
    }

    private String where(Search search, MapSqlParameterSource params) {
        StringBuilder where = new StringBuilder(" WHERE TRUE");
        if (search.role() != null) {
            where.append(" AND u.role = :role");
            params.addValue("role", search.role().name());
        }
        if (!search.q().isEmpty()) {
            where.append(" AND (u.nickname ILIKE :q ESCAPE '!' OR u.email ILIKE :q ESCAPE '!')");
            String escaped = search.q().replace("!", "!!").replace("%", "!%").replace("_", "!_");
            params.addValue("q", "%" + escaped + "%");
        }
        return where.toString();
    }
}
