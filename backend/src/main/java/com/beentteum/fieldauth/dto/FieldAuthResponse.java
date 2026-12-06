package com.beentteum.fieldauth.dto;

import java.time.Instant;

/**
 * 현장 인증 결과.
 *
 * @param visitToken       제보 API 에 함께 보내는 값 (= field_auth_sessions.session_id). 로그인한 본인만 사용할 수 있다.
 * @param cafeId           인증한 카페 ID
 * @param cafeName         인증한 카페 이름
 * @param distanceMeters   인증 시점의 카페까지 거리(m, 반올림). 현재 인증 조회 시에는 null
 * @param authenticatedAt  인증 시각
 * @param expiresAt        만료 시각 (인증 후 15분)
 * @param remainingSeconds 만료까지 남은 시간(초)
 */
public record FieldAuthResponse(
        String visitToken,
        String cafeId,
        String cafeName,
        Long distanceMeters,
        Instant authenticatedAt,
        Instant expiresAt,
        long remainingSeconds
) {
}
