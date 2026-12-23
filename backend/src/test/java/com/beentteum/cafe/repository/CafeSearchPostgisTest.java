package com.beentteum.cafe.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.beentteum.admin.model.CafeOutletType;
import com.beentteum.admin.model.CafeVisitPurpose;
import com.beentteum.admin.model.CafeWifiType;
import com.beentteum.cafe.dto.CafeSearchFilters;
import com.beentteum.cafe.dto.CafeSearchQuery;
import com.beentteum.cafe.dto.CafeSearchQuery.Sort;
import com.beentteum.cafe.dto.CafeSearchResponse;
import com.beentteum.cafe.dto.CafeSearchResponse.Item;
import com.beentteum.cafe.service.CafeSearchService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

@Tag("db")
class CafeSearchPostgisTest {

    private CafeV4TestSchema database;
    private CafeSearchService service;

    @BeforeEach
    void createIsolatedSchema() {
        database = CafeV4TestSchema.open("CAFE_SEARCH", "cafe_search_");
        database.migrate();
        database.sql().execute("""
                INSERT INTO cafes (cafe_id, name, address, road_address, location, status) VALUES
                  (1, 'Alpha Cafe', '구주소 동네', '새주소 도로', ST_SetSRID(ST_MakePoint(127, 37), 4326), 'ACTIVE'),
                  (2, 'Beta Cafe', '다른 동네', NULL, ST_SetSRID(ST_MakePoint(127.05, 37), 4326), 'ACTIVE'),
                  (3, 'Cafe 100%', NULL, NULL, NULL, 'ACTIVE'),
                  (4, 'Closed Cafe', NULL, NULL, ST_SetSRID(ST_MakePoint(127, 37), 4326), 'INACTIVE');
                INSERT INTO cafe_space_info (cafe_id, wifi_available, outlet_available, business_hours) VALUES
                  (1, TRUE, FALSE, '{"mon":"09:00-18:00"}'), (2, TRUE, TRUE, NULL);
                """);
        service = new CafeSearchService(new CafeSearchRepository(database.namedSql(), JsonMapper.builder().build()));
    }

    @AfterEach
    void removeOwnedSchema() {
        if (database != null) {
            database.close();
        }
    }

    @Test
    void searchesNameAndBothAddressesAndEscapesWildcards() {
        for (String keyword : new String[]{"alpha", "구주소", "새주소"}) {
            var result = search(query(keyword, null, null, 0, 20));
            assertThat(result.items()).extracting(Item::cafeId).containsExactly("1");
            assertThat(result.items().getFirst().address()).isEqualTo("새주소 도로");
        }
        assertThat(search(query("%", null, null, 0, 20)).items())
                .extracting(Item::cafeId).containsExactly("3");
        assertThat(search(query("Closed", null, null, 0, 20)).items()).isEmpty();
    }

    @Test
    void combinesBooleanFiltersAndPreservesUnknownSpaceInformation() {
        assertThat(search(query(null, true, true, 0, 20)).items())
                .extracting(Item::cafeId).containsExactly("2");
        assertThat(search(query(null, true, false, 0, 20)).items())
                .extracting(Item::cafeId).containsExactly("1");
        Item item = search(query("100%", null, null, 0, 20)).items().getFirst();
        assertThat(item.wifiAvailable()).isNull();
        assertThat(item.outletAvailable()).isNull();
        assertThat(item.businessHours()).isNull();
        assertThat(item.spaceInfoUpdatedAt()).isNull();
        assertThat(item.location()).isNull();
    }

    @Test
    void boundsIncludeBoundaryAndExcludeMissingLocations() {
        var query = new CafeSearchQuery(null, null, null, 37.0, 127.0, 37.01, 127.01,
                null, null, null, null, null);
        assertThat(search(query).items()).extracting(Item::cafeId).containsExactly("1");
    }

    @Test
    void sortsByDistanceWithMissingCoordinatesLast() {
        var query = new CafeSearchQuery(null, null, null, null, null, null, null,
                37.0, 127.05, Sort.DISTANCE_ASC, null, null);
        var items = search(query).items();
        assertThat(items).extracting(Item::cafeId).containsExactly("2", "1", "3");
        assertThat(items.getFirst().distanceMeters()).isZero();
        assertThat(items.get(1).distanceMeters()).isBetween(4400L, 4500L);
        assertThat(items.getLast().distanceMeters()).isNull();
    }

    @Test
    void pagesByNameWithLookaheadAndReturnsEmptyBeyondLastPage() {
        var first = search(query(null, null, null, 0, 2));
        var last = search(query(null, null, null, 1, 2));
        assertThat(first.items()).extracting(Item::cafeId).containsExactly("1", "2");
        assertThat(first.hasNext()).isTrue();
        assertThat(last.items()).extracting(Item::cafeId).containsExactly("3");
        assertThat(last.hasNext()).isFalse();
        assertThat(search(query(null, null, null, 2, 2)).items()).isEmpty();
    }

    @Test
    void combinesExactRegionPurposeOrAndFacilityFiltersWithoutDroppingLegacyData() {
        database.sql().execute("""
                UPDATE cafes SET road_address = '서울특별시 마포구 도로', registration_status = 'NEEDS_UPDATE'
                WHERE cafe_id = 1;
                UPDATE cafes SET address = '서울특별시 성동구 동네' WHERE cafe_id IN (2, 4);
                UPDATE cafe_space_info SET wifi_type = 'OPEN', outlet_type = 'NONE', visit_purposes = '["STUDY"]'
                WHERE cafe_id = 1;
                UPDATE cafe_space_info SET visit_purposes = '["WORK"]' WHERE cafe_id = 2;
                INSERT INTO cafes (cafe_id, name) VALUES (5, 'Empty purposes');
                INSERT INTO cafe_space_info (cafe_id, visit_purposes) VALUES (3, NULL), (5, '[]');
                """);
        var seoul = new CafeSearchFilters("서울특별시", null, List.of(), null, null);
        assertThat(service.search(query(null, null, null, 0, 20), seoul).items())
                .extracting(Item::cafeId).containsExactly("1", "2");

        var purposes = new CafeSearchFilters(null, null,
                List.of(CafeVisitPurpose.STUDY, CafeVisitPurpose.WORK), null, null);
        assertThat(service.search(query(null, null, null, 0, 20), purposes).items())
                .extracting(Item::cafeId).containsExactly("1", "2");
        assertThat(search(query("Empty purposes", null, null, 0, 20)).items().getFirst().visitPurposes()).isEmpty();
        assertThat(search(query("100%", null, null, 0, 20)).items().getFirst().visitPurposes()).isNull();
        assertThat(search(query(null, true, null, 0, 20)).items())
                .extracting(Item::cafeId).containsExactly("1", "2");

        var open = new CafeSearchFilters(null, null, List.of(), CafeWifiType.OPEN, null);
        assertThat(service.search(query(null, true, null, 0, 20), open).items())
                .extracting(Item::cafeId).containsExactly("1");

        var allFilters = new CafeSearchFilters("서울특별시", "마포구",
                List.of(CafeVisitPurpose.STUDY, CafeVisitPurpose.WORK), CafeWifiType.OPEN, CafeOutletType.NONE);
        var bounded = new CafeSearchQuery("Alpha", true, false, 37.0, 127.0, 37.01, 127.01,
                null, null, null, 0, 1);
        var result = service.search(bounded, allFilters);
        assertThat(result.items()).extracting(Item::cafeId).containsExactly("1");
        var item = result.items().getFirst();
        assertThat(item.sido()).isEqualTo("서울특별시");
        assertThat(item.sigungu()).isEqualTo("마포구");
        assertThat(item.visitPurposes()).containsExactly("STUDY");
        assertThat(item.wifiType()).isEqualTo("OPEN");
        assertThat(item.outletType()).isEqualTo("NONE");
        assertThat(result.hasNext()).isFalse();

        var wrongDistrict = new CafeSearchFilters("서울특별시", "성동구", allFilters.visitPurposes(),
                allFilters.wifiType(), allFilters.outletType());
        assertThat(service.search(bounded, wrongDistrict).items()).isEmpty();
        assertThat(search(query(null, null, null, 0, 20)).items())
                .extracting(Item::cafeId).containsExactly("1", "2", "3", "5");
    }

    @Test
    void paginatesDistinctCafesAndUsesOnlyMainImage() {
        database.sql().execute("""
                INSERT INTO cafe_images (cafe_id, image_url, image_type, original_filename, sort_order) VALUES
                  (1, '/uploads/cafes/1/main.jpg', 'MAIN', 'main.jpg', 0),
                  (1, '/uploads/cafes/1/extra1.jpg', 'ADDITIONAL', 'extra1.jpg', 1),
                  (1, '/uploads/cafes/1/extra2.jpg', 'ADDITIONAL', 'extra2.jpg', 2),
                  (2, '/uploads/cafes/2/extra.jpg', 'ADDITIONAL', 'extra.jpg', 1);
                """);
        var first = search(query(null, null, null, 0, 2));
        assertThat(first.items()).extracting(Item::cafeId).containsExactly("1", "2");
        assertThat(first.items().getFirst().imageUrl()).isEqualTo("/uploads/cafes/1/main.jpg");
        assertThat(first.items().get(1).imageUrl()).isNull();
        assertThat(first.hasNext()).isTrue();
        var last = search(query(null, null, null, 1, 2));
        assertThat(last.items()).extracting(Item::cafeId).containsExactly("3");
        assertThat(last.items().getFirst().imageUrl()).isNull();
        assertThat(last.hasNext()).isFalse();
    }

    private CafeSearchResponse search(CafeSearchQuery query) {
        return service.search(query, CafeSearchFilters.NONE);
    }

    private CafeSearchQuery query(String keyword, Boolean wifi, Boolean outlet, int page, int size) {
        return new CafeSearchQuery(keyword, wifi, outlet, null, null, null, null,
                null, null, null, page, size);
    }
}
