
package com.beentteum.admin.model;

/**
 * 카페 이미지 유형 및 허용 순서.
 */
public enum CafeImageType {

    MAIN(0, 0),
    ADDITIONAL(1, 4);

    private final int minSortOrder;
    private final int maxSortOrder;

    CafeImageType(int minSortOrder, int maxSortOrder) {
        this.minSortOrder = minSortOrder;
        this.maxSortOrder = maxSortOrder;
    }

    public int getMinSortOrder() {
        return minSortOrder;
    }

    public int getMaxSortOrder() {
        return maxSortOrder;
    }

    public boolean isValidSortOrder(int sortOrder) {
        return sortOrder >= minSortOrder
                && sortOrder <= maxSortOrder;
    }
}
