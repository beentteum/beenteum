package com.beentteum.mypage.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record MyPageResponse(
        ProfileDto profile,
        SummaryDto summary,
        ActivityInsightDto activityInsight,
        List<MyReportDto> recentReports,
        List<FavoriteCafeDto> favorites
) {
    public record ProfileDto(
            Long userId,
            String email,
            String role,
            String status,
            OffsetDateTime joinedAt
    ) {
    }

    public record SummaryDto(
            long reportCount,
            long validReportCount,
            long favoriteCount,
            double validReportRate
    ) {
    }

    public record ActivityInsightDto(
            OffsetDateTime lastReportedAt,
            String topReportedCafeName,
            long topReportedCafeCount,
            String badgeLabel
    ) {
    }

    public record MyReportDto(
            Long reportId,
            Long cafeId,
            String cafeName,
            String cafeAddress,
            String congestion,
            String seatAvailability,
            String noiseLevel,
            String partySize,
            String status,
            OffsetDateTime reportedAt
    ) {
    }

    public record FavoriteCafeDto(
            Long cafeId,
            String name,
            String address,
            String roadAddress,
            String seatType,
            String noiseLevel,
            String congestionState,
            String congestion,
            OffsetDateTime favoritedAt
    ) {
    }
}