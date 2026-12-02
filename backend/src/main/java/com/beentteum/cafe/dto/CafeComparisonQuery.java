package com.beentteum.cafe.dto;

import java.util.List;

/** Raw query parameter values, before conversion or validation. */
public record CafeComparisonQuery(List<String> cafeIds, List<String> originLat, List<String> originLng) {}
