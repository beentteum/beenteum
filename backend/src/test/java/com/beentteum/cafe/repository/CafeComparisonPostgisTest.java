package com.beentteum.cafe.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.beentteum.cafe.dto.CafeComparisonQuery;
import com.beentteum.cafe.dto.CafeComparisonResponse.Item;
import com.beentteum.cafe.service.CafeComparisonService;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import tools.jackson.databind.json.JsonMapper;

@Tag("db")
class CafeComparisonPostgisTest {

    private Connection connection;
    private CafeComparisonService service;

    @BeforeEach
    void createIsolatedSchema() throws Exception {
        String url = System.getenv("CAFE_COMPARISON_TEST_DB_URL");
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("CAFE_COMPARISON_TEST_DB_URL must point to a dedicated PostgreSQL test database");
        }
        connection = new DriverManagerDataSource(url, System.getenv("CAFE_COMPARISON_TEST_DB_USER"),
                System.getenv("CAFE_COMPARISON_TEST_DB_PASSWORD")).getConnection();
        connection.setAutoCommit(false);
        String schema = "cafe_comparison_" + UUID.randomUUID().toString().replace("-", "");
        try (var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
            statement.execute("SET LOCAL search_path TO " + schema + ", public");
        }
        ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/migration/V1__init_schema.sql"));
        try (var statement = connection.createStatement()) {
            statement.execute("""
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
        }
        var jdbc = new NamedParameterJdbcTemplate(new SingleConnectionDataSource(connection, true));
        service = new CafeComparisonService(new CafeComparisonRepository(jdbc, JsonMapper.builder().build()));
    }

    @AfterEach
    void rollbackSchemaAndFixtures() throws Exception {
        if (connection != null) {
            try (Connection testConnection = connection) {
                testConnection.rollback();
            }
        }
    }

    @Test
    void readsMultipleCafesInRequestOrderUsingV1Types() {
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
