package com.beentteum.cafe.dto;

import java.util.List;

public record ComparisonItemResponse(List<Item> items, int count, int maxCount, boolean canCompare) {
    public static final int MAX_COUNT = 3;

    public static ComparisonItemResponse of(List<Item> items) {
        return new ComparisonItemResponse(List.copyOf(items), items.size(), MAX_COUNT, items.size() >= 2);
    }

    public record Item(String cafeId, String name) {}
}
