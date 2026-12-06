package com.beentteum.cafe.service;

import com.beentteum.cafe.dto.CafeDetailResponse;
import com.beentteum.cafe.dto.CafeDetailResponse.CongestionStatusDto;
import com.beentteum.cafe.repository.CafeDetailRepository;
import com.beentteum.cafe.repository.CafeDetailRepository.WeightedReportRow;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CafeDetailService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int RECENT_REPORT_MINUTES = 60;
    private static final int MIN_EXPECTED_SAMPLE_COUNT = 8;

    private final CafeDetailRepository cafeDetailRepository;

    public CafeDetailService(CafeDetailRepository cafeDetailRepository) {
        this.cafeDetailRepository = cafeDetailRepository;
    }

    public CafeDetailResponse getCafeDetail(Long cafeId) {
        var cafe = cafeDetailRepository.findCafeById(cafeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));

        CongestionStatusDto congestion = resolveCongestion(cafeId);

        return new CafeDetailResponse(
                cafe.cafeId(),
                cafe.name(),
                cafe.address(),
                cafe.roadAddress(),
                cafe.latitude(),
                cafe.longitude(),
                cafe.adminDongCode(),
                cafe.commercialAreaCode(),
                cafe.status(),
                cafe.spaceInfo(),
                congestion
        );
    }

    private CongestionStatusDto resolveCongestion(Long cafeId) {
        List<WeightedReportRow> recentReports =
                cafeDetailRepository.findRecentValidReportsWithWeight(cafeId, RECENT_REPORT_MINUTES);

        if (!recentReports.isEmpty()) {
            Map<String, Double> scoreByLevel = new HashMap<>();
            for (WeightedReportRow row : recentReports) {
                if (row.congestion() != null) {
                    scoreByLevel.merge(row.congestion(), row.weight(), Double::sum);
                }
            }

            String topCongestion = scoreByLevel.entrySet().stream()
                    .max(Map.Entry.<String, Double>comparingByValue()
                            .thenComparing(entry -> latestTimestampForCongestion(recentReports, entry.getKey()),
                                    Comparator.nullsLast(Comparator.naturalOrder())))
                    .map(Map.Entry::getKey)
                    .orElse(recentReports.get(0).congestion());

            WeightedReportRow latestRow = recentReports.get(0);
            return new CongestionStatusDto(
                    "CURRENT",
                    topCongestion,
                    latestRow.seatAvailability(),
                    latestRow.noiseLevel(),
                    null,
                    latestRow.reportedAt(),
                    "최근 60분 VALID 제보 시간 가중치 기준 현재 혼잡도입니다."
            );
        }

        ZonedDateTime now = ZonedDateTime.now(KST);
        int dayOfWeek = now.getDayOfWeek().getValue();
        int hourSlot = now.getHour();

        var expected = cafeDetailRepository.findExpectedCongestion(
                cafeId, dayOfWeek, hourSlot, MIN_EXPECTED_SAMPLE_COUNT);
        if (expected.isPresent()) {
            return expected.get();
        }

        return new CongestionStatusDto(
                "INSUFFICIENT_DATA",
                null,
                null,
                null,
                0,
                null,
                "현재 혼잡도 및 예상 집계(VALID 8건 이상) 데이터가 충분하지 않습니다."
        );
    }

    private java.time.OffsetDateTime latestTimestampForCongestion(List<WeightedReportRow> rows, String level) {
        return rows.stream()
                .filter(r -> level.equals(r.congestion()))
                .map(WeightedReportRow::reportedAt)
                .filter(java.util.Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null);
    }
}