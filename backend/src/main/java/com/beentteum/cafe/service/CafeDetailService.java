package com.beentteum.cafe.service;

import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import com.beentteum.cafe.dto.CafeDetailResponse;
import com.beentteum.cafe.dto.CafeDetailResponse.CongestionStatusDto;
import com.beentteum.cafe.repository.CafeDetailRepository;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CafeDetailService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int RECENT_REPORT_MINUTES = 30;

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
        var recentReport = cafeDetailRepository.findRecentValidReport(cafeId, RECENT_REPORT_MINUTES);
        if (recentReport.isPresent()) {
            return recentReport.get();
        }

        ZonedDateTime now = ZonedDateTime.now(KST);
        int dayOfWeek = now.getDayOfWeek().getValue();
        int hourSlot = now.getHour();

        var expected = cafeDetailRepository.findExpectedCongestion(cafeId, dayOfWeek, hourSlot);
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
                "현재 혼잡도 및 예상 집계 데이터가 충분하지 않습니다."
        );
    }
}