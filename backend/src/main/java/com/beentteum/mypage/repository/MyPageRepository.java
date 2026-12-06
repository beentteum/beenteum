package com.beentteum.mypage.repository;

import com.beentteum.mypage.dto.MyPageResponse.FavoriteCafeDto;
import com.beentteum.mypage.dto.MyPageResponse.MyReportDto;
import com.beentteum.mypage.dto.MyPageResponse.ProfileDto;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MyPageRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public MyPageRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Long> findUserIdByEmail(String email) {
        String sql = "SELECT user_id FROM users WHERE email = :email";
        return jdbc.query(sql, Map.of("email", email), (rs, rowNum) -> rs.getLong("user_id"))
                .stream().findFirst();
    }

    public Optional<ProfileDto> findProfileById(Long userId) {
        String sql = """
                SELECT user_id, email, role, status, created_at
                FROM users
                WHERE user_id = :userId
                """;
        return jdbc.query(sql, Map.of("userId", userId), (rs, rowNum) -> new ProfileDto(
                rs.getLong("user_id"),
                rs.getString("email"),
                rs.getString("role"),
                rs.getString("status"),
                rs.getObject("created_at", OffsetDateTime.class)
        )).stream().findFirst();
    }

    public long countReportsByUserId(Long userId, boolean validOnly) {
        String sql = validOnly
                ? "SELECT COUNT(*) FROM reports WHERE user_id = :userId AND status = 'VALID'"
                : "SELECT COUNT(*) FROM reports WHERE user_id = :userId";
        Long count = jdbc.queryForObject(sql, Map.of("userId", userId), Long.class);
        return count != null ? count : 0L;
    }

    public long countFavoritesByUserId(Long userId) {
        String sql = "SELECT COUNT(*) FROM favorites WHERE user_id = :userId";
        Long count = jdbc.queryForObject(sql, Map.of("userId", userId), Long.class);
        return count != null ? count : 0L;
    }

    public Optional<OffsetDateTime> findLastReportedAt(Long userId) {
        String sql = """
                SELECT MAX(reported_at)
                FROM reports
                WHERE user_id = :userId
                """;
        return jdbc.query(sql, Map.of("userId", userId),
                (rs, rowNum) -> rs.getObject(1, OffsetDateTime.class))
                .stream()
                .filter(java.util.Objects::nonNull)
                .findFirst();
    }

    public Optional<TopCafeStat> findTopReportedCafe(Long userId) {
        String sql = """
                SELECT
                    c.name AS cafe_name,
                    COUNT(*) AS cnt
                FROM reports r
                JOIN cafes c ON c.cafe_id = r.cafe_id
                WHERE r.user_id = :userId
                GROUP BY c.cafe_id, c.name
                ORDER BY cnt DESC, MAX(r.reported_at) DESC
                LIMIT 1
                """;
        return jdbc.query(sql, Map.of("userId", userId),
                (rs, rowNum) -> new TopCafeStat(rs.getString("cafe_name"), rs.getLong("cnt")))
                .stream()
                .findFirst();
    }

    public List<MyReportDto> findReportsByUserId(Long userId, int limit) {
        String sql = """
                SELECT
                    r.report_id,
                    r.cafe_id,
                    c.name AS cafe_name,
                    c.address AS cafe_address,
                    r.congestion,
                    r.seat_availability,
                    r.noise_level,
                    r.party_size,
                    r.status,
                    r.reported_at
                FROM reports r
                JOIN cafes c ON c.cafe_id = r.cafe_id
                WHERE r.user_id = :userId
                ORDER BY r.reported_at DESC
                LIMIT :limit
                """;
        var params = new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("limit", limit);

        return jdbc.query(sql, params, (rs, rowNum) -> new MyReportDto(
                rs.getLong("report_id"),
                rs.getLong("cafe_id"),
                rs.getString("cafe_name"),
                rs.getString("cafe_address"),
                rs.getString("congestion"),
                rs.getString("seat_availability"),
                rs.getString("noise_level"),
                rs.getString("party_size"),
                rs.getString("status"),
                rs.getObject("reported_at", OffsetDateTime.class)
        ));
    }

    public List<FavoriteCafeDto> findFavoritesByUserId(Long userId, int dayOfWeek, int hourSlot) {
        String sql = """
                SELECT
                    f.cafe_id,
                    c.name,
                    c.address,
                    c.road_address,
                    s.seat_type,
                    s.noise_level,
                    recent.congestion AS recent_congestion,
                    agg.congestion AS expected_congestion,
                    f.created_at AS favorited_at
                FROM favorites f
                JOIN cafes c ON c.cafe_id = f.cafe_id
                LEFT JOIN cafe_space_info s ON s.cafe_id = c.cafe_id
                LEFT JOIN LATERAL (
                    SELECT r.congestion
                    FROM reports r
                    WHERE r.cafe_id = c.cafe_id
                      AND r.status = 'VALID'
                      AND r.reported_at >= (CURRENT_TIMESTAMP - interval '30 minutes')
                    ORDER BY r.reported_at DESC
                    LIMIT 1
                ) recent ON true
                LEFT JOIN congestion_aggregates agg
                  ON agg.cafe_id = c.cafe_id
                 AND agg.day_of_week = :dayOfWeek
                 AND agg.hour_slot = :hourSlot
                 AND agg.sample_count > 0
                WHERE f.user_id = :userId
                  AND c.status = 'ACTIVE'
                ORDER BY f.created_at DESC
                """;
        var params = new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("dayOfWeek", dayOfWeek)
                .addValue("hourSlot", hourSlot);

        return jdbc.query(sql, params, (rs, rowNum) -> {
            String recentCongestion = rs.getString("recent_congestion");
            String expectedCongestion = rs.getString("expected_congestion");

            String state;
            String congestion;
            if (recentCongestion != null) {
                state = "CURRENT";
                congestion = recentCongestion;
            } else if (expectedCongestion != null) {
                state = "EXPECTED";
                congestion = expectedCongestion;
            } else {
                state = "INSUFFICIENT_DATA";
                congestion = null;
            }

            return new FavoriteCafeDto(
                    rs.getLong("cafe_id"),
                    rs.getString("name"),
                    rs.getString("address"),
                    rs.getString("road_address"),
                    rs.getString("seat_type"),
                    rs.getString("noise_level"),
                    state,
                    congestion,
                    rs.getObject("favorited_at", OffsetDateTime.class)
            );
        });
    }

    public boolean existsActiveCafe(Long cafeId) {
        String sql = "SELECT COUNT(*) FROM cafes WHERE cafe_id = :cafeId AND status = 'ACTIVE'";
        Long count = jdbc.queryForObject(sql, Map.of("cafeId", cafeId), Long.class);
        return count != null && count > 0;
    }

    public void addFavorite(Long userId, Long cafeId) {
        String sql = """
                INSERT INTO favorites (user_id, cafe_id)
                VALUES (:userId, :cafeId)
                ON CONFLICT (user_id, cafe_id) DO NOTHING
                """;
        jdbc.update(sql, Map.of("userId", userId, "cafeId", cafeId));
    }

    public int removeFavorite(Long userId, Long cafeId) {
        String sql = "DELETE FROM favorites WHERE user_id = :userId AND cafe_id = :cafeId";
        return jdbc.update(sql, Map.of("userId", userId, "cafeId", cafeId));
    }

    public record TopCafeStat(String cafeName, long count) {
    }
}