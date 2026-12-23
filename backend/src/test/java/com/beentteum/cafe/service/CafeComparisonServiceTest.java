package com.beentteum.cafe.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import com.beentteum.cafe.dto.CafeComparisonQuery;
import com.beentteum.cafe.dto.CafeComparisonResponse.Item;
import com.beentteum.cafe.repository.CafeComparisonRepository;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;

class CafeComparisonServiceTest {

    private final CafeComparisonRepository repository = mock(CafeComparisonRepository.class);
    private final CafeComparisonService service = new CafeComparisonService(repository);

    @Test
    void returnsTwoOrThreeCafesInRequestOrder() {
        when(repository.findActiveCafes(List.of(205L, 101L), null, null))
                .thenReturn(List.of(item("101"), item("205")));
        when(repository.findActiveCafes(List.of(205L, 101L, Long.MAX_VALUE), 37.5, 127.03))
                .thenReturn(List.of(item("101"), item(Long.toString(Long.MAX_VALUE)), item("205")));

        assertThat(service.compare(new CafeComparisonQuery(List.of("205", "101"), null, null)).items())
                .extracting(Item::cafeId).containsExactly("205", "101");
        assertThat(service.compare(new CafeComparisonQuery(List.of("205", "0101", Long.toString(Long.MAX_VALUE)),
                List.of("37.50"), List.of("127.03"))).items())
                .extracting(Item::cafeId).containsExactly("205", "101", Long.toString(Long.MAX_VALUE));
    }

    @Test
    void invalidIdsNeverReachRepository() {
        rejects(new CafeComparisonQuery(null, null, null));
        for (List<String> ids : List.of(List.of("1"), List.of("1", "2", "3", "4"), List.of("101", "0101"),
                List.of("1", ""), List.of("1", "-2"), List.of("1", "a"), List.of("1", "0"),
                List.of("1", "9223372036854775808"))) {
            rejects(new CafeComparisonQuery(ids, null, null));
        }
        verifyNoInteractions(repository);
    }

    @Test
    void invalidCoordinatesNeverReachRepository() {
        List<String> ids = List.of("1", "2");
        rejects(new CafeComparisonQuery(ids, List.of("37"), null));
        rejects(new CafeComparisonQuery(ids, null, List.of("127")));
        rejects(new CafeComparisonQuery(ids, List.of("37", "38"), List.of("127")));
        for (String invalid : List.of("", "north", "90.1", "NaN", "Infinity", "-Infinity")) {
            rejects(new CafeComparisonQuery(ids, List.of(invalid), List.of("127")));
        }
        rejects(new CafeComparisonQuery(ids, List.of("37"), List.of("-180.1")));
        verifyNoInteractions(repository);
    }

    @Test
    void missingCafeFailsEntireComparison() {
        when(repository.findActiveCafes(List.of(1L, 2L), null, null)).thenReturn(List.of(item("1")));
        assertThatThrownBy(() -> service.compare(new CafeComparisonQuery(List.of("1", "2"), null, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private void rejects(CafeComparisonQuery query) {
        assertThatThrownBy(() -> service.compare(query)).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT_VALUE));
    }

    private Item item(String id) {
        return new Item(id, "Cafe", null, null, null, null, null, false, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null);
    }
}
