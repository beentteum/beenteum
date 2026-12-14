package com.beentteum.admin.dto;

import com.beentteum.admin.model.CafeRegistrationStatus;
import java.time.Instant;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * 관리자 카페 목록 조회 응답.
 */
public record AdminCafeListResponse(
        List<Item> items,
        int page,
        int size,
        long totalElements,
        long totalPages,
        boolean hasNext
) {

    /**
     * 관리자 카페 목록의 개별 카페 정보.
     */
    public record Item(
            String cafeId,
            String name,
            String address,
            String roadAddress,
            String region,
            String sido,
            String sigungu,
            String sigunguCode,
            JsonNode businessHours,
            Integer seatCount,
            CafeRegistrationStatus registrationStatus,
            Instant createdAt,
            Instant updatedAt
    ) {
    }
}
