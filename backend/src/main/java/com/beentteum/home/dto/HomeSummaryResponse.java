package com.beentteum.home.dto;

public record HomeSummaryResponse(
        long activeCafeCount,
        long spaceInfoCafeCount,
        long recentValidReportCount
) {
}
