
package com.beentteum.admin.model;

/**
 * 카페 Wi-Fi 이용 유형.
 */
public enum CafeWifiType {
    OPEN,
    PASSWORD_REQUIRED,
    NONE;

    public boolean isAvailable() {
        return this != NONE;
    }
}
