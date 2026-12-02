package com.beentteum.cafe.dto;

import java.time.Instant;
import java.util.List;

import tools.jackson.databind.JsonNode;

public record CafeComparisonResponse(List<Item> items) {

    public record Item(
            String cafeId,
            String name,
            String address,
            Location location,
            Long distanceMeters,
            String imageUrl,
            JsonNode currentCongestion,
            Boolean wifiAvailable,
            Boolean outletAvailable,
            String noiseLevel,
            String seatType,
            Integer seatCount,
            JsonNode businessHours,
            Instant spaceInfoUpdatedAt
    ) {}

    public record Location(double lat, double lng) {}
}
