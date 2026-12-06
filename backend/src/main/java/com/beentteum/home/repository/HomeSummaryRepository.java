package com.beentteum.home.repository;

import com.beentteum.home.dto.HomeSummaryResponse;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class HomeSummaryRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public HomeSummaryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public HomeSummaryResponse findSummary() {
        String sql = """
                SELECT
                    (
                        SELECT COUNT(*)
                        FROM cafes c
                        WHERE c.status = 'ACTIVE'
                    ) AS active_cafe_count,
                    (
                        SELECT COUNT(DISTINCT c.cafe_id)
                        FROM cafes c
                        INNER JOIN cafe_space_info s
                            ON s.cafe_id = c.cafe_id
                        WHERE c.status = 'ACTIVE'
                    ) AS space_info_cafe_count,
                    (
                        SELECT COUNT(*)
                        FROM reports r
                        WHERE r.status = 'VALID'
                          AND r.reported_at >= CURRENT_TIMESTAMP - INTERVAL '7 days'
                    ) AS recent_valid_report_count
                """;

        return jdbc.queryForObject(
                sql,
                Map.of(),
                (rs, rowNum) -> new HomeSummaryResponse(
                        rs.getLong("active_cafe_count"),
                        rs.getLong("space_info_cafe_count"),
                        rs.getLong("recent_valid_report_count")
                )
        );
    }
}
