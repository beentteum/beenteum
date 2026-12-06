package com.beentteum.cafe.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.beentteum.cafe.dto.CafeDetailResponse;
import com.beentteum.cafe.dto.CafeDetailResponse.CongestionStatusDto;
import com.beentteum.cafe.dto.CafeDetailResponse.SpaceInfoDto;
import com.beentteum.cafe.repository.CafeDetailRepository;
import com.beentteum.cafe.repository.CafeDetailRepository.CafeBaseRow;
import com.beentteum.cafe.repository.CafeDetailRepository.WeightedReportRow;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CafeDetailServiceTest {

    private CafeDetailRepository cafeDetailRepository;
    private CafeDetailService cafeDetailService;

    @BeforeEach
    void setUp() {
        cafeDetailRepository = mock(CafeDetailRepository.class);
        cafeDetailService = new CafeDetailService(cafeDetailRepository);
    }

    private CafeBaseRow sampleCafe(Long cafeId) {
        return new CafeBaseRow(
                cafeId,
                "Test Cafe",
                "Seoul Address",
                "Seoul Road Address",
                37.5,
                127.0,
                "11000",
                "20000",
                "ACTIVE",
                new SpaceInfoDto("TABLE", 30, true, true, "MODERATE", "{}")
        );
    }

    @Test
    void getCafeDetailThrowsNotFoundWhenCafeMissing() {
        when(cafeDetailRepository.findCafeById(999L)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(
                BusinessException.class,
                () -> cafeDetailService.getCafeDetail(999L)
        );
        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    void getCafeDetailUsesWeightedRecentReportsForCurrentCongestion() {
        Long cafeId = 1L;
        OffsetDateTime now = OffsetDateTime.of(2026, 12, 6, 17, 50, 0, 0, ZoneOffset.of("+09:00"));

        when(cafeDetailRepository.findCafeById(cafeId)).thenReturn(Optional.of(sampleCafe(cafeId)));
        when(cafeDetailRepository.findRecentValidReportsWithWeight(cafeId, 60)).thenReturn(List.of(
                new WeightedReportRow("SPARE", "PLENTY", "QUIET", now.minusMinutes(5), 1.5),
                new WeightedReportRow("CROWDED", "FEW", "LOUD", now.minusMinutes(20), 1.0),
                new WeightedReportRow("CROWDED", "FEW", "LOUD", now.minusMinutes(40), 0.5)
        ));

        CafeDetailResponse response = cafeDetailService.getCafeDetail(cafeId);

        assertEquals("CURRENT", response.congestion().state());
        assertEquals("SPARE", response.congestion().congestion());
        assertEquals("PLENTY", response.congestion().seatAvailability());
    }

    @Test
    void getCafeDetailUsesExpectedCongestionWhenNoRecentReports() {
        Long cafeId = 2L;
        OffsetDateTime updatedAt = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.of("+09:00"));
        CongestionStatusDto expectedDto = new CongestionStatusDto(
                "EXPECTED", "NORMAL", null, null, 10, updatedAt, "expected"
        );

        when(cafeDetailRepository.findCafeById(cafeId)).thenReturn(Optional.of(sampleCafe(cafeId)));
        when(cafeDetailRepository.findRecentValidReportsWithWeight(cafeId, 60)).thenReturn(List.of());
        when(cafeDetailRepository.findExpectedCongestion(eq(cafeId), anyInt(), anyInt(), eq(8)))
                .thenReturn(Optional.of(expectedDto));

        CafeDetailResponse response = cafeDetailService.getCafeDetail(cafeId);

        assertEquals("EXPECTED", response.congestion().state());
        assertEquals("NORMAL", response.congestion().congestion());
        assertEquals(10, response.congestion().sampleCount());
        verify(cafeDetailRepository).findExpectedCongestion(eq(cafeId), anyInt(), anyInt(), eq(8));
    }

    @Test
    void getCafeDetailReturnsInsufficientDataWhenNeitherRecentNorExpectedAvailable() {
        Long cafeId = 3L;

        when(cafeDetailRepository.findCafeById(cafeId)).thenReturn(Optional.of(sampleCafe(cafeId)));
        when(cafeDetailRepository.findRecentValidReportsWithWeight(cafeId, 60)).thenReturn(List.of());
        when(cafeDetailRepository.findExpectedCongestion(eq(cafeId), anyInt(), anyInt(), eq(8)))
                .thenReturn(Optional.empty());

        CafeDetailResponse response = cafeDetailService.getCafeDetail(cafeId);

        assertEquals("INSUFFICIENT_DATA", response.congestion().state());
        assertEquals(0, response.congestion().sampleCount());
    }
}
