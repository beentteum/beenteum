package com.beentteum.admin.analysis;

import com.beentteum.admin.analysis.CongestionCalculator.Report;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AdminAnalysisRepository {

    /** region 은 V4 의 cafes.sigungu (관리자 카페 목록의 지역 기준과 같다). 없으면 null */
    public record Cafe(long id, String name, String address, String region) {
    }

    private final NamedParameterJdbcTemplate jdbc;

    public AdminAnalysisRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Cafe> activeCafes() {
        return jdbc.query("""
                        SELECT cafe_id, name, COALESCE(NULLIF(BTRIM(road_address), ''), address) AS address,
                               NULLIF(BTRIM(sigungu), '') AS region
                        FROM cafes WHERE status = 'ACTIVE' ORDER BY name, cafe_id
                        """, Map.of(),
                (row, n) -> new Cafe(row.getLong("cafe_id"), row.getString("name"), row.getString("address"),
                        row.getString("region")));
    }

    // shortcut: 기간 내 VALID 제보를 모두 읽어 Java 에서 계산, 제보가 수만 건이 되면 SQL 집계나 캐시로
    public List<Report> validReports(Instant after, Instant until) {
        return jdbc.query("""
                        SELECT cafe_id, congestion, reported_at FROM reports
                        WHERE status = 'VALID' AND reported_at >= :after AND reported_at <= :until
                        """,
                Map.of("after", after.atOffset(ZoneOffset.UTC), "until", until.atOffset(ZoneOffset.UTC)),
                (row, n) -> new Report(row.getLong("cafe_id"), row.getString("congestion"),
                        row.getObject("reported_at", OffsetDateTime.class).toInstant()));
    }
}
