package com.beentteum.cafe.repository;

import com.beentteum.cafe.dto.ComparisonItemResponse.Item;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ComparisonItemRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public ComparisonItemRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<ListRow> findList(long userId) {
        return Optional.ofNullable(jdbc.query("""
                SELECT u.status, active.cafe_id, active.name
                FROM users u
                LEFT JOIN LATERAL (
                    SELECT c.cafe_id, c.name, i.position
                    FROM comparison_items i
                    JOIN cafes c ON c.cafe_id = i.cafe_id AND c.status = 'ACTIVE'
                    WHERE i.user_id = u.user_id AND u.status = 'ACTIVE'
                ) active ON TRUE
                WHERE u.user_id = :userId
                ORDER BY active.position
                """, Map.of("userId", userId), rs -> {
            if (!rs.next()) {
                return null;
            }
            String status = rs.getString("status");
            var items = new ArrayList<Item>();
            do {
                String cafeId = rs.getString("cafe_id");
                if (cafeId != null) {
                    items.add(new Item(cafeId, rs.getString("name")));
                }
            } while (rs.next());
            return new ListRow(status, items);
        }));
    }

    public Optional<String> lockUser(long userId) {
        return jdbc.query("SELECT status FROM users WHERE user_id = :userId FOR UPDATE",
                Map.of("userId", userId), (rs, row) -> rs.getString("status")).stream().findFirst();
    }

    public List<StoredItem> findStored(long userId) {
        return jdbc.query("""
                SELECT cafe_id, position FROM comparison_items
                WHERE user_id = :userId ORDER BY position
                """, Map.of("userId", userId),
                (rs, row) -> new StoredItem(rs.getLong("cafe_id"), rs.getInt("position")));
    }

    public List<LockedCafe> lockCafes(Collection<Long> cafeIds) {
        if (cafeIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query("""
                SELECT cafe_id, status FROM cafes WHERE cafe_id IN (:cafeIds)
                ORDER BY cafe_id ASC FOR SHARE
                """, Map.of("cafeIds", cafeIds),
                (rs, row) -> new LockedCafe(rs.getLong("cafe_id"), rs.getString("status")));
    }

    public void deleteInactive(long userId) {
        jdbc.update("""
                DELETE FROM comparison_items i USING cafes c
                WHERE i.user_id = :userId AND i.cafe_id = c.cafe_id AND c.status <> 'ACTIVE'
                """, Map.of("userId", userId));
    }

    public void delete(long userId, long cafeId) {
        jdbc.update("DELETE FROM comparison_items WHERE user_id = :userId AND cafe_id = :cafeId",
                Map.of("userId", userId, "cafeId", cafeId));
    }

    public void deleteAll(long userId) {
        jdbc.update("DELETE FROM comparison_items WHERE user_id = :userId", Map.of("userId", userId));
    }

    public void move(long userId, long cafeId, int position) {
        jdbc.update("""
                UPDATE comparison_items SET position = :position
                WHERE user_id = :userId AND cafe_id = :cafeId
                """, Map.of("userId", userId, "cafeId", cafeId, "position", position));
    }

    public void insert(long userId, long cafeId, int position) {
        jdbc.update("""
                INSERT INTO comparison_items (user_id, cafe_id, position) VALUES (:userId, :cafeId, :position)
                """, Map.of("userId", userId, "cafeId", cafeId, "position", position));
    }

    public record ListRow(String status, List<Item> items) {}
    public record StoredItem(long cafeId, int position) {}
    public record LockedCafe(long cafeId, String status) {}
}
