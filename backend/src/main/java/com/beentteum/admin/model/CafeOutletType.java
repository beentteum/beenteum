
package com.beentteum.admin.model;

/**
 * 카페 콘센트 이용 유형.
 */
public enum CafeOutletType {
    ALL,
    PARTIAL,
    NONE;

    public boolean isAvailable() {
        return this != NONE;
    }
}
