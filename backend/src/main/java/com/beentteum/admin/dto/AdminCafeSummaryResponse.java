
package com.beentteum.admin.dto;

/**
 * 관리자 카페 등록 현황 통계 응답.
 * 활성 상태(ACTIVE)인 카페를 기준으로 집계한다.
 */
public record AdminCafeSummaryResponse(
        long totalCount,
        long completedCount,
        long pendingCount,
        long needsUpdateCount
) {
}
