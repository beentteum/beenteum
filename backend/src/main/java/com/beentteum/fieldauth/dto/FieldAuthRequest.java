package com.beentteum.fieldauth.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 현장 인증 요청. QR 코드 값과 현재 위치(GPS)를 함께 보낸다.
 * <p>
 * 위치 좌표는 반경 판정에만 사용하고 DB/로그 어디에도 저장하지 않는다.
 */
public record FieldAuthRequest(
        @NotBlank(message = "QR 코드 값은 필수입니다.")
        @Size(max = 255, message = "QR 코드 값이 너무 깁니다.")
        String qrToken,

        @NotNull(message = "위도는 필수입니다.")
        @DecimalMin(value = "-90.0", message = "위도 범위가 올바르지 않습니다.")
        @DecimalMax(value = "90.0", message = "위도 범위가 올바르지 않습니다.")
        Double latitude,

        @NotNull(message = "경도는 필수입니다.")
        @DecimalMin(value = "-180.0", message = "경도 범위가 올바르지 않습니다.")
        @DecimalMax(value = "180.0", message = "경도 범위가 올바르지 않습니다.")
        Double longitude
) {
    public FieldAuthRequest {
        qrToken = qrToken == null ? null : qrToken.strip();
    }
}
