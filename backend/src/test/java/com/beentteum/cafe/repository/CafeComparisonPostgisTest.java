package com.beentteum.cafe.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import com.beentteum.cafe.dto.CafeComparisonQuery;
import com.beentteum.cafe.dto.CafeComparisonResponse.Item;
import com.beentteum.cafe.service.CafeComparisonService;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

@Tag("db")
class CafeComparisonPostgisTest {

    private CafeV4TestSchema database;
    private CafeComparisonService service;

    @BeforeEach
    void createIsolatedSchema() {
        database = CafeV4TestSchema.open("CAFE_COMPARISON", "cafe_comparison_");
        database.migrate();
        database.sql().execute("""
                INSERT INTO cafes (cafe_id, name, address, road_address, location, status) VALUES
                  (1, 'Alpha Cafe', '구주소 동네', '새주소 도로', ST_SetSRID(ST_MakePoint(127, 37), 4326), 'ACTIVE'),
                  (2, 'Beta Cafe', '다른 동네', NULL, ST_SetSRID(ST_MakePoint(127.05, 37), 4326), 'ACTIVE'),
                  (3, 'Cafe 100%', NULL, NULL, NULL, 'ACTIVE'),
                  (4, 'Closed Cafe', NULL, NULL, ST_SetSRID(ST_MakePoint(127, 37), 4326), 'INACTIVE');
                INSERT INTO cafe_space_info
                  (cafe_id, wifi_available, outlet_available, noise_level, seat_type, seat_count,
                   business_hours, updated_at)
                VALUES
                  (1, TRUE, FALSE, 'QUIET', 'TABLE', 18, '{"mon":"09:00-18:00"}', '2026-11-23T04:00:00Z');
                """);
        service = new CafeComparisonService(new CafeComparisonRepository(database.namedSql(), JsonMapper.builder().build()));
    }

    @AfterEach
    void removeOwnedSchema() {
        if (database != null) {
            database.close();
        }
    }

    @Test
    void preservesV1ResponseFieldsAndRequestOrderOnV4() {
        var query = new CafeComparisonQuery(List.of("3", "2", "1"), List.of("37"), List.of("127.05"));
        var items = service.compare(query).items();
        assertThat(items).extracting(Item::cafeId).containsExactly("3", "2", "1");

        Item noLocation = items.getFirst();
        assertThat(noLocation.location()).isNull();
        assertThat(noLocation.distanceMeters()).isNull();

        Item noSpaceInfo = items.get(1);
        assertThat(noSpaceInfo.address()).isEqualTo("다른 동네");
        assertThat(noSpaceInfo.distanceMeters()).isZero();
        assertThat(noSpaceInfo.wifiAvailable()).isNull();
        assertThat(noSpaceInfo.outletAvailable()).isNull();
        assertThat(noSpaceInfo.seatCount()).isNull();
        assertThat(noSpaceInfo.businessHours()).isNull();
        assertThat(noSpaceInfo.spaceInfoUpdatedAt()).isNull();

        Item complete = items.getLast();
        assertThat(complete.address()).isEqualTo("새주소 도로");
        assertThat(complete.location().lat()).isEqualTo(37);
        assertThat(complete.location().lng()).isEqualTo(127);
        assertThat(complete.distanceMeters()).isBetween(4400L, 4500L);
        assertThat(complete.wifiAvailable()).isTrue();
        assertThat(complete.outletAvailable()).isFalse();
        assertThat(complete.noiseLevel()).isEqualTo("QUIET");
        assertThat(complete.seatType()).isEqualTo("TABLE");
        assertThat(complete.seatCount()).isEqualTo(18);
        assertThat(complete.businessHours().get("mon").asString()).isEqualTo("09:00-18:00");
        assertThat(complete.spaceInfoUpdatedAt()).isEqualTo(Instant.parse("2026-11-23T04:00:00Z"));
        assertThat(complete.imageUrl()).isNull();
        assertThat(complete.currentCongestion()).isNull();
    }

    @Test
    void returnsOnlyMainImageAndPreservesV4ValuesAndMissingSpaceInReverseOrder() {
        database.sql().execute("""
                UPDATE cafes SET road_address = '서울특별시 마포구 도로' WHERE cafe_id = 1;
                UPDATE cafe_space_info SET wifi_type = 'PASSWORD_REQUIRED', outlet_type = 'NONE',
                    visit_purposes = '["WORK", "STUDY"]',
                    single_seat_count = 0, double_seat_count = 4, four_seat_count = 8
                WHERE cafe_id = 1;
                INSERT INTO cafe_space_info (cafe_id, visit_purposes) VALUES (2, '[]');
                INSERT INTO cafe_images (cafe_id, image_url, image_type, original_filename, sort_order) VALUES
                  (1, '/uploads/cafes/1/main.jpg', 'MAIN', 'main.jpg', 0),
                  (1, '/uploads/cafes/1/extra1.jpg', 'ADDITIONAL', 'extra1.jpg', 1),
                  (1, '/uploads/cafes/1/extra2.jpg', 'ADDITIONAL', 'extra2.jpg', 2),
                  (2, '/uploads/cafes/2/extra.jpg', 'ADDITIONAL', 'extra.jpg', 1);
                """);
        var items = service.compare(new CafeComparisonQuery(List.of("3", "2", "1"), null, null)).items();
        assertThat(items).extracting(Item::cafeId).containsExactly("3", "2", "1");
        assertThat(items.getFirst().visitPurposes()).isNull();
        assertThat(items.getFirst().wifiType()).isNull();
        assertThat(items.getFirst().singleSeatCount()).isNull();
        assertThat(items.get(1).visitPurposes()).isEmpty();
        assertThat(items.get(1).imageUrl()).isNull();
        var enriched = items.getLast();
        assertThat(enriched.imageUrl()).isEqualTo("/uploads/cafes/1/main.jpg");
        assertThat(enriched.sido()).isEqualTo("서울특별시");
        assertThat(enriched.sigungu()).isEqualTo("마포구");
        assertThat(enriched.wifiType()).isEqualTo("PASSWORD_REQUIRED");
        assertThat(enriched.outletType()).isEqualTo("NONE");
        assertThat(enriched.visitPurposes()).containsExactly("WORK", "STUDY");
        assertThat(enriched.singleSeatCount()).isZero();
        assertThat(enriched.doubleSeatCount()).isEqualTo(4);
        assertThat(enriched.fourSeatCount()).isEqualTo(8);
        assertThat(enriched.groupSeatCount()).isNull();
        assertThat(enriched.seatCount()).isEqualTo(18);
        assertThat(enriched.currentCongestion()).isNull();
    }

    @Test
    void distanceIsAbsentWithoutOrigin() {
        var result = service.compare(new CafeComparisonQuery(List.of("2", "1"), null, null));
        assertThat(result.items()).extracting(Item::distanceMeters).containsOnlyNulls();
    }

    @Test
    void inactiveAndMissingCafesFailEntireRequest() {
        for (String unavailable : List.of("4", "99")) {
            var query = new CafeComparisonQuery(List.of("1", unavailable), null, null);
            assertThatThrownBy(() -> service.compare(query)).isInstanceOfSatisfying(BusinessException.class,
                    error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
        }
    }
}
