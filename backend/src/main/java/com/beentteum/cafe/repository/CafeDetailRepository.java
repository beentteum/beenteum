package com.beentteum.cafe.repository;

import com.beentteum.cafe.dto.CafeDetailResponse.CongestionStatusDto;
import com.beentteum.cafe.dto.CafeDetailResponse.SpaceInfoDto;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CafeDetailRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public CafeDetailRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<CafeBaseRow> findCafeById(Long cafeId) {
        String sql = """
                SELECT
                    c.cafe_id,
                    c.name,
                    c.address,
                    c.road_address,
                    ST_Y(c.location::geometry) AS latitude,
                    ST_X(c.location::geometry) AS longitude,
                    c.admin_dong_code,
                    c.commercial_area_code,
                    c.status,
                    s.seat_type,
                    s.seat_count,
                    s.outlet_available,
                    s.wifi_available,
                    s.noise_level,
                    s.business_hours::text AS business_hours_json
                FROM cafes c
                LEFT JOIN cafe_space_info s ON s.cafe_id = c.cafe_id
                WHERE c.cafe_id = :cafeId
                """;
        var params = new MapSqlParameterSource("cafeId", cafeId);
        return jdbc.query(sql, params, (rs, rowNum) -> mapCafeBaseRow(rs)).stream().findFirst();
    }

    public List<WeightedReportRow> findRecentValidReportsWithWeight(Long cafeId, int minutesWindow) {
        String sql = """
                SELECT
                    congestion,
                    seat_availability,
                    noise_level,
                    reported_at,
                    CASE
                        WHEN EXTRACT(EPOCH FROM (CURRENT_TIMESTAMP - reported_at)) <= 900 THEN 1.5
                        WHEN EXTRACT(EPOCH FROM (CURRENT_TIMESTAMP - reported_at)) <= 1800 THEN 1.0
                        ELSE 0.5
                    END AS weight
                FROM reports
                WHERE cafe_id = :cafeId
                  AND status = 'VALID'
                  AND reported_at >= (CURRENT_TIMESTAMP - (:minutes || ' minutes')::interval)
                ORDER BY reported_at DESC
                """;
        var params = new MapSqlParameterSource()
                .addValue("cafeId", cafeId)
                .addValue("minutes", minutesWindow);

        return jdbc.query(sql, params, (rs, rowNum) -> new WeightedReportRow(
                rs.getString("congestion"),
                rs.getString("seat_availability"),
                rs.getString("noise_level"),
                rs.getObject("reported_at", OffsetDateTime.class),
                rs.getDouble("weight")
        ));
    }

    public Optional<CongestionStatusDto> findExpectedCongestion(
            Long cafeId, int dayOfWeek, int hourSlot, int minSampleCount) {
        String sql = """
                SELECT
                    congestion,
                    sample_count,
                    updated_at
                FROM congestion_aggregates
                WHERE cafe_id = :cafeId
                  AND day_of_week = :dayOfWeek
                  AND hour_slot = :hourSlot
                  AND sample_count >= :minSampleCount
                  AND congestion IS NOT NULL
                """;
        var params = Map.of(
                "cafeId", cafeId,
                "dayOfWeek", dayOfWeek,
                "hourSlot", hourSlot,
                "minSampleCount", minSampleCount
        );

        return jdbc.query(sql, params, (rs, rowNum) -> new CongestionStatusDto(
                "EXPECTED",
                rs.getString("congestion"),
                null,
                null,
                rs.getInt("sample_count"),
                rs.getObject("updated_at", OffsetDateTime.class),
                "최근 제보가 없어 해당 요일·시간대 집계(VALID 8건 이상) 기준 예상 혼잡도를 표시합니다."
        )).stream().findFirst();
    }

    private CafeBaseRow mapCafeBaseRow(ResultSet rs) throws SQLException {
        SpaceInfoDto spaceInfo = new SpaceInfoDto(
                rs.getString("seat_type"),
                rs.getObject("seat_count", Integer.class),
                rs.getObject("outlet_available", Boolean.class),
                rs.getObject("wifi_available", Boolean.class),
                rs.getString("noise_level"),
                rs.getString("business_hours_json")
        );
        return new CafeBaseRow(
                rs.getLong("cafe_id"),
                rs.getString("name"),
                rs.getString("address"),
                rs.getString("road_address"),
                rs.getObject("latitude", Double.class),
                rs.getObject("longitude", Double.class),
                rs.getString("admin_dong_code"),
                rs.getString("commercial_area_code"),
                rs.getString("status"),
                spaceInfo
        );
    }

    public record CafeBaseRow(
            Long cafeId,
            String name,
            String address,
            String roadAddress,
            Double latitude,
            Double longitude,
            String adminDongCode,
            String commercialAreaCode,
            String status,
            SpaceInfoDto spaceInfo
    ) {
    }

    public record WeightedReportRow(
            String congestion,
            String seatAvailability,
            String noiseLevel,
            OffsetDateTime reportedAt,
            double weight
    ) {
    }
}