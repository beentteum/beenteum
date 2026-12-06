package com.beentteum.cafe.dto;

import java.time.OffsetDateTime;

public record CafeDetailResponse(
        Long cafeId,
        String name,
        String address,
        String roadAddress,
        Double latitude,
        Double longitude,
        String adminDongCode,
        String commercialAreaCode,
        String status,
        SpaceInfoDto spaceInfo,
        CongestionStatusDto congestion
) {
    public record SpaceInfoDto(
            String seatType,
            Integer seatCount,
            Boolean outletAvailable,
            Boolean wifiAvailable,
            String noiseLevel,
            String businessHoursJson
    ) {
    }

    public record CongestionStatusDto(
            String state,
            String congestion,
            String seatAvailability,
            String noiseLevel,
            Integer sampleCount,
            OffsetDateTime updatedAt,
            String guideMessage
    ) {
    }
}