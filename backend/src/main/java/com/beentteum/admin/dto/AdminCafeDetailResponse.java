package com.beentteum.admin.dto;

import com.beentteum.admin.model.CafeNoiseLevel;
import com.beentteum.admin.model.CafeOutletType;
import com.beentteum.admin.model.CafeRegistrationStatus;
import com.beentteum.admin.model.CafeVisitPurpose;
import com.beentteum.admin.model.CafeWifiType;
import java.time.Instant;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * 관리자 카페 상세 조회 응답.
 * 카페 기본 정보, 공간 정보, 이미지 및 관리 정보를 반환한다.
 */
public record AdminCafeDetailResponse(
        String cafeId,
        String name,
        String phoneNumber,
        String address,
        String roadAddress,
        String detailAddress,
        String region,
        String sido,
        String sigungu,
        String sigunguCode,
        Location location,
        String status,
        CafeRegistrationStatus registrationStatus,
        SpaceInfo spaceInfo,
        List<Image> images,
        Instant createdAt,
        Instant updatedAt
) {

    /**
     * 카페 위치 좌표.
     */
    public record Location(
            double lat,
            double lng
    ) {
    }

    /**
     * 카페 공간 상세 정보.
     */
    public record SpaceInfo(
            JsonNode businessHours,
            String seatType,
            Integer seatCount,
            SeatComposition seatComposition,
            CafeOutletType outletType,
            Boolean outletAvailable,
            CafeWifiType wifiType,
            Boolean wifiAvailable,
            CafeNoiseLevel noiseLevel,
            List<CafeVisitPurpose> visitPurposes
    ) {
    }

    /**
     * 좌석 유형별 구성 정보.
     */
    public record SeatComposition(
            Integer singleSeatCount,
            Integer doubleSeatCount,
            Integer fourSeatCount,
            Integer groupSeatCount
    ) {
    }

    /**
     * 카페 이미지 정보.
     */
    public record Image(
            String imageId,
            String imageUrl,
            String imageType,
            String originalFilename,
            Integer sortOrder
    ) {
    }
}
