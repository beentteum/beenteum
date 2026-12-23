package com.beentteum.cafe.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;

import com.beentteum.cafe.dto.CafeComparisonResponse;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class CafeComparisonRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final JsonMapper jsonMapper;

    public CafeComparisonRepository(NamedParameterJdbcTemplate jdbc, JsonMapper jsonMapper) {
        this.jdbc = jdbc;
        this.jsonMapper = jsonMapper;
    }

    public List<CafeComparisonResponse.Item> findActiveCafes(List<Long> ids, Double originLat, Double originLng) {
        MapSqlParameterSource params = new MapSqlParameterSource("ids", ids);
        String distance = "NULL::double precision";
        if (originLat != null) {
            distance = """
                    ST_Distance(c.location::geography,
                        ST_SetSRID(ST_MakePoint(:originLng, :originLat), 4326)::geography)
                    """;
            params.addValue("originLng", originLng).addValue("originLat", originLat);
        }

        String sql = """
                SELECT c.cafe_id, c.name, COALESCE(NULLIF(BTRIM(c.road_address), ''), c.address) AS address,
                       ST_Y(c.location) AS lat, ST_X(c.location) AS lng,
                       s.wifi_available, s.outlet_available, s.noise_level, s.seat_type, s.seat_count, s.business_hours,
                       s.updated_at, m.image_url, c.sido, c.sigungu, s.visit_purposes,
                       s.wifi_type, s.outlet_type,
                       s.single_seat_count, s.double_seat_count, s.four_seat_count, s.group_seat_count,
                       %s AS distance_meters
                FROM cafes c
                LEFT JOIN cafe_space_info s ON s.cafe_id = c.cafe_id
                LEFT JOIN cafe_images m ON m.cafe_id = c.cafe_id AND m.image_type = 'MAIN'
                WHERE c.status = 'ACTIVE' AND c.cafe_id IN (:ids)
                """.formatted(distance);

        return jdbc.query(sql, params, this::mapItem);
    }

    private CafeComparisonResponse.Item mapItem(ResultSet row, int rowNumber) throws SQLException {
        Double latitude = row.getObject("lat", Double.class);
        Double distance = row.getObject("distance_meters", Double.class);
        String businessHours = row.getString("business_hours");
        OffsetDateTime updatedAt = row.getObject("updated_at", OffsetDateTime.class);
        return new CafeComparisonResponse.Item(
                Long.toString(row.getLong("cafe_id")),
                row.getString("name"),
                row.getString("address"),
                latitude == null ? null : new CafeComparisonResponse.Location(latitude, row.getDouble("lng")),
                distance == null ? null : Math.round(distance),
                row.getString("image_url"),
                null,
                row.getObject("wifi_available", Boolean.class),
                row.getObject("outlet_available", Boolean.class),
                row.getString("noise_level"),
                row.getString("seat_type"),
                row.getObject("seat_count", Integer.class),
                businessHours == null ? null : jsonMapper.readTree(businessHours),
                updatedAt == null ? null : updatedAt.toInstant(),
                row.getString("sido"),
                row.getString("sigungu"),
                CafeVisitPurposes.read(jsonMapper, row.getString("visit_purposes")),
                row.getString("wifi_type"),
                row.getString("outlet_type"),
                row.getObject("single_seat_count", Integer.class),
                row.getObject("double_seat_count", Integer.class),
                row.getObject("four_seat_count", Integer.class),
                row.getObject("group_seat_count", Integer.class));
    }
}
