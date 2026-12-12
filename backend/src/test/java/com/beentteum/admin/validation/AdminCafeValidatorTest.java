
package com.beentteum.admin.validation;

import com.beentteum.admin.dto.AdminCafeCreateRequest;
import com.beentteum.admin.dto.AdminCafeCreateRequest.Location;
import com.beentteum.admin.dto.AdminCafeCreateRequest.SpaceInfo;
import com.beentteum.admin.dto.AdminCafeCreateRequest.SeatComposition;
import com.beentteum.admin.model.CafeNoiseLevel;
import com.beentteum.admin.model.CafeOutletType;
import com.beentteum.admin.model.CafeVisitPurpose;
import com.beentteum.admin.model.CafeWifiType;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class AdminCafeValidatorTest {

    private final AdminCafeValidator validator =
            new AdminCafeValidator();

    // ==================================================
    // 신규 등록 요청 검증
    // ==================================================

    @Test
    @DisplayName("정상적인 카페 등록 요청은 검증을 통과한다")
    void validCreateRequest() {
        AdminCafeCreateRequest request =
                new AdminCafeCreateRequest(
                        "빈틈 테스트 카페",
                        "02-1234-5678",
                        "서울특별시 성동구 행당동",
                        "서울특별시 성동구 왕십리로 200",
                        "2층",
                        new Location(37.561, 127.037),
                        new SpaceInfo(
                                Map.of(
                                        "mon", "09:00-22:00",
                                        "sun", "CLOSED"
                                ),
                                null,
                                48,
                                new SeatComposition(16, 16, 12, 4),
                                CafeOutletType.PARTIAL,
                                CafeWifiType.PASSWORD_REQUIRED,
                                CafeNoiseLevel.QUIET,
                                List.of(
                                        CafeVisitPurpose.STUDY,
                                        CafeVisitPurpose.WORK
                                )
                        )
                );

        assertDoesNotThrow(
                () -> validator.validateCreate(request)
        );
    }

    @Test
    @DisplayName("등록 요청 자체가 null이면 검증에 실패한다")
    void nullCreateRequest() {
        assertInvalid(() -> validator.validateCreate(null));
    }

    @Test
    @DisplayName("공간 정보는 생략할 수 있다")
    void optionalSpaceInfo() {
        assertDoesNotThrow(
                () -> validator.validateSpaceInfo(null)
        );
    }

    // ==================================================
    // 주소 검증
    // ==================================================

    @Test
    @DisplayName("지번 주소만 존재해도 검증을 통과한다")
    void addressOnly() {
        assertDoesNotThrow(
                () -> validator.validateAddress(
                        "서울특별시 성동구 행당동", null
                )
        );
    }

    @Test
    @DisplayName("도로명 주소만 존재해도 검증을 통과한다")
    void roadAddressOnly() {
        assertDoesNotThrow(
                () -> validator.validateAddress(
                        null, "서울특별시 성동구 왕십리로 200"
                )
        );
    }

    @Test
    @DisplayName("두 주소가 모두 null이면 검증에 실패한다")
    void missingAddress() {
        assertInvalid(
                () -> validator.validateAddress(null, null)
        );
    }

    @Test
    @DisplayName("두 주소가 모두 공백이면 검증에 실패한다")
    void blankAddress() {
        assertInvalid(
                () -> validator.validateAddress(" ", "")
        );
    }

    // ==================================================
    // 위치 좌표 검증
    // ==================================================

    @Test
    @DisplayName("정상 좌표는 검증을 통과한다")
    void validLocation() {
        assertDoesNotThrow(
                () -> validator.validateLocation(
                        new Location(37.561, 127.037)
                )
        );
    }

    @Test
    @DisplayName("좌표 경계값은 허용한다")
    void boundaryLocation() {
        assertDoesNotThrow(
                () -> validator.validateLocation(
                        new Location(-90.0, -180.0)
                )
        );

        assertDoesNotThrow(
                () -> validator.validateLocation(
                        new Location(90.0, 180.0)
                )
        );
    }

    @Test
    @DisplayName("위치 객체가 null이면 검증에 실패한다")
    void missingLocation() {
        assertInvalid(
                () -> validator.validateLocation(null)
        );
    }

    @Test
    @DisplayName("위도 또는 경도가 누락되면 검증에 실패한다")
    void missingCoordinate() {
        assertInvalid(
                () -> validator.validateLocation(
                        new Location(null, 127.0)
                )
        );

        assertInvalid(
                () -> validator.validateLocation(
                        new Location(37.0, null)
                )
        );
    }

    @ParameterizedTest
    @ValueSource(doubles = {-91.0, 91.0})
    @DisplayName("위도 허용 범위를 벗어나면 검증에 실패한다")
    void invalidLatitude(double latitude) {
        assertInvalid(
                () -> validator.validateLocation(
                        new Location(latitude, 127.0)
                )
        );
    }

    @ParameterizedTest
    @ValueSource(doubles = {-181.0, 181.0})
    @DisplayName("경도 허용 범위를 벗어나면 검증에 실패한다")
    void invalidLongitude(double longitude) {
        assertInvalid(
                () -> validator.validateLocation(
                        new Location(37.0, longitude)
                )
        );
    }

    @Test
    @DisplayName("NaN 및 무한대 좌표는 허용하지 않는다")
    void nonFiniteLocation() {
        assertInvalid(
                () -> validator.validateLocation(
                        new Location(Double.NaN, 127.0)
                )
        );

        assertInvalid(
                () -> validator.validateLocation(
                        new Location(
                                37.0,
                                Double.POSITIVE_INFINITY
                        )
                )
        );
    }

    // ==================================================
    // 영업시간 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "09:00-22:00",
            "22:00-02:00",
            "00:00-23:59",
            "CLOSED"
    })
    @DisplayName("정상 영업시간은 검증을 통과한다")
    void validBusinessHours(String hours) {
        assertDoesNotThrow(
                () -> validator.validateBusinessHours(
                        Map.of("mon", hours)
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "09:00-09:00",
            "25:00-22:00",
            "09:00-24:00",
            "09:00-",
            "9:00-22:00",
            "09:60-22:00",
            "INVALID",
            "",
            " "
    })
    @DisplayName("잘못된 영업시간은 검증에 실패한다")
    void invalidBusinessHours(String hours) {
        assertInvalid(
                () -> validator.validateBusinessHours(
                        Map.of("mon", hours)
                )
        );
    }

    @Test
    @DisplayName("허용되지 않은 요일은 검증에 실패한다")
    void invalidWeekday() {
        assertInvalid(
                () -> validator.validateBusinessHours(
                        Map.of("monday", "09:00-22:00")
                )
        );
    }

    @Test
    @DisplayName("영업시간 정보 전체는 생략할 수 있다")
    void optionalBusinessHours() {
        assertDoesNotThrow(
                () -> validator.validateBusinessHours(null)
        );

        assertDoesNotThrow(
                () -> validator.validateBusinessHours(Map.of())
        );
    }

    @Test
    @DisplayName("요일별 영업시간에 null을 입력할 수 없다")
    void nullBusinessHoursValue() {
        Map<String, String> hours =
                new java.util.HashMap<>();

        hours.put("mon", null);

        assertInvalid(
                () -> validator.validateBusinessHours(hours)
        );
    }

    // ==================================================
    // 좌석 구성 검증
    // ==================================================

    @Test
    @DisplayName("전체 좌석 수와 구성 합계가 일치한다")
    void matchingSeatComposition() {
        assertDoesNotThrow(
                () -> validator.validateSeatComposition(
                        48,
                        new SeatComposition(16, 16, 12, 4)
                )
        );
    }

    @Test
    @DisplayName("전체 좌석 수가 음수이면 검증에 실패한다")
    void negativeSeatCount() {
        assertInvalid(
                () -> validator.validateSeatComposition(-1, null)
        );
    }

    @Test
    @DisplayName("좌석 유형별 수량이 음수이면 검증에 실패한다")
    void negativeSeatComposition() {
        assertInvalid(
                () -> validator.validateSeatComposition(
                        48,
                        new SeatComposition(-1, 16, 12, 4)
                )
        );
    }

    @Test
    @DisplayName("전체 좌석 수와 구성 합계가 다르면 실패한다")
    void mismatchedSeatComposition() {
        assertInvalid(
                () -> validator.validateSeatComposition(
                        60,
                        new SeatComposition(16, 16, 12, 4)
                )
        );
    }

    @Test
    @DisplayName("일부 좌석 구성의 합계가 전체보다 작으면 허용한다")
    void partialSeatComposition() {
        assertDoesNotThrow(
                () -> validator.validateSeatComposition(
                        48,
                        new SeatComposition(16, null, 12, null)
                )
        );
    }

    @Test
    @DisplayName("일부 좌석 구성의 합계가 전체를 초과하면 실패한다")
    void excessivePartialSeatComposition() {
        assertInvalid(
                () -> validator.validateSeatComposition(
                        20,
                        new SeatComposition(16, null, 12, null)
                )
        );
    }

    @Test
    @DisplayName("전체 좌석 수는 생략할 수 있다")
    void optionalTotalSeatCount() {
        assertDoesNotThrow(
                () -> validator.validateSeatComposition(
                        null,
                        new SeatComposition(16, 16, 12, 4)
                )
        );
    }

    @Test
    @DisplayName("좌석 구성은 생략할 수 있다")
    void optionalSeatComposition() {
        assertDoesNotThrow(
                () -> validator.validateSeatComposition(48, null)
        );
    }

    @Test
    @DisplayName("모든 좌석 수가 0이면 허용한다")
    void zeroSeats() {
        assertDoesNotThrow(
                () -> validator.validateSeatComposition(
                        0,
                        new SeatComposition(0, 0, 0, 0)
                )
        );
    }

    @Test
    @DisplayName("좌석 구성 합계가 Integer 범위를 초과하면 실패한다")
    void seatCompositionOverflow() {
        assertInvalid(
                () -> validator.validateSeatComposition(
                        null,
                        new SeatComposition(
                                Integer.MAX_VALUE,
                                Integer.MAX_VALUE,
                                0,
                                0
                        )
                )
        );
    }

    // ==================================================
    // 방문 목적 검증
    // ==================================================

    @Test
    @DisplayName("방문 목적의 중복을 제거하고 입력 순서를 유지한다")
    void normalizeVisitPurposes() {
        List<CafeVisitPurpose> result =
                validator.normalizeVisitPurposes(
                        List.of(
                                CafeVisitPurpose.STUDY,
                                CafeVisitPurpose.WORK,
                                CafeVisitPurpose.STUDY,
                                CafeVisitPurpose.REST
                        )
                );

        assertEquals(
                List.of(
                        CafeVisitPurpose.STUDY,
                        CafeVisitPurpose.WORK,
                        CafeVisitPurpose.REST
                ),
                result
        );
    }

    @Test
    @DisplayName("방문 목적 전체가 null이면 null을 반환한다")
    void nullVisitPurposes() {
        assertNull(
                validator.normalizeVisitPurposes(null)
        );
    }

    @Test
    @DisplayName("빈 방문 목적 배열은 허용한다")
    void emptyVisitPurposes() {
        assertEquals(
                List.of(),
                validator.normalizeVisitPurposes(List.of())
        );
    }

    @Test
    @DisplayName("방문 목적 배열 내부의 null은 허용하지 않는다")
    void nullVisitPurposeElement() {
        assertInvalid(
                () -> validator.normalizeVisitPurposes(
                        Arrays.asList(
                                CafeVisitPurpose.STUDY,
                                null
                        )
                )
        );
    }

    // ==================================================
    // 공통 검증 메서드
    // ==================================================

    private void assertInvalid(Runnable action) {
        BusinessException exception =
                assertThrows(
                        BusinessException.class,
                        action::run
                );

        assertEquals(
                ErrorCode.INVALID_INPUT_VALUE,
                exception.getErrorCode()
        );
    }
}
