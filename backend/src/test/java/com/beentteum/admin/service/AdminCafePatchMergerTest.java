
package com.beentteum.admin.service;

import com.beentteum.admin.dto.AdminCafeCreateRequest;
import com.beentteum.admin.dto.AdminCafeCreateRequest.Location;
import com.beentteum.admin.dto.AdminCafeCreateRequest.SpaceInfo;
import com.beentteum.admin.dto.AdminCafeCreateRequest.SeatComposition;
import com.beentteum.admin.dto.AdminCafeUpdateRequest;
import com.beentteum.admin.model.CafeNoiseLevel;
import com.beentteum.admin.model.CafeOutletType;
import com.beentteum.admin.model.CafeVisitPurpose;
import com.beentteum.admin.model.CafeWifiType;
import com.beentteum.admin.validation.AdminCafePatchValidator;
import com.beentteum.admin.validation.AdminCafeValidator;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class AdminCafePatchMergerTest {

    private static ValidatorFactory validatorFactory;
    private static AdminCafePatchMerger merger;

    private final JsonMapper jsonMapper =
            JsonMapper.builder().build();

    @BeforeAll
    static void setUp() {
        validatorFactory =
                Validation.buildDefaultValidatorFactory();

        merger = new AdminCafePatchMerger(
                new AdminCafePatchValidator(),
                new AdminCafeValidator(),
                validatorFactory.getValidator()
        );
    }

    @AfterAll
    static void tearDown() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    // ==================================================
    // 기본 정보 병합
    // ==================================================

    @Test
    @DisplayName("카페명만 변경하고 나머지 정보는 유지한다")
    void mergeNameOnly() {
        var current = currentCafe();

        var result = merge(
                current,
                """
                {
                    "name": "빈틈 수정 카페"
                }
                """
        );

        assertEquals("빈틈 수정 카페", result.name());
        assertEquals(current.phoneNumber(), result.phoneNumber());
        assertEquals(current.address(), result.address());
        assertEquals(current.roadAddress(), result.roadAddress());
        assertEquals(current.detailAddress(), result.detailAddress());
        assertEquals(current.location(), result.location());
        assertEquals(current.spaceInfo(), result.spaceInfo());
    }

    @Test
    @DisplayName("여러 기본 정보를 동시에 변경할 수 있다")
    void mergeBasicInformation() {
        var result = merge(
                currentCafe(),
                """
                {
                    "name": "빈틈 수정 카페",
                    "phoneNumber": "02-9876-5432",
                    "detailAddress": "3층"
                }
                """
        );

        assertEquals("빈틈 수정 카페", result.name());
        assertEquals("02-9876-5432", result.phoneNumber());
        assertEquals("3층", result.detailAddress());
    }

    @Test
    @DisplayName("선택 항목에 null을 전달하면 기존 값을 제거한다")
    void clearOptionalFields() {
        var result = merge(
                currentCafe(),
                """
                {
                    "phoneNumber": null,
                    "detailAddress": null
                }
                """
        );

        assertNull(result.phoneNumber());
        assertNull(result.detailAddress());
    }

    @Test
    @DisplayName("공백 문자열은 정규화한다")
    void normalizeStrings() {
        var result = merge(
                currentCafe(),
                """
                {
                    "name": "  빈틈 수정 카페  ",
                    "phoneNumber": "   "
                }
                """
        );

        assertEquals("빈틈 수정 카페", result.name());
        assertNull(result.phoneNumber());
    }

    @Test
    @DisplayName("기존 카페가 존재하지 않으면 404 예외가 발생한다")
    void missingCurrentCafe() {
        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> merge(null, "{\"name\":\"빈틈 카페\"}")
        );

        assertEquals(
                ErrorCode.RESOURCE_NOT_FOUND,
                exception.getErrorCode()
        );
    }

    // ==================================================
    // 주소 병합
    // ==================================================

    @Test
    @DisplayName("지번 주소를 제거해도 도로명 주소가 있으면 허용한다")
    void clearAddress() {
        var result = merge(
                currentCafe(),
                "{\"address\":null}"
        );

        assertNull(result.address());
        assertNotNull(result.roadAddress());
    }

    @Test
    @DisplayName("도로명 주소를 제거해도 지번 주소가 있으면 허용한다")
    void clearRoadAddress() {
        var result = merge(
                currentCafe(),
                "{\"roadAddress\":null}"
        );

        assertNull(result.roadAddress());
        assertNotNull(result.address());
    }

    @Test
    @DisplayName("병합 후 두 주소가 모두 없으면 검증에 실패한다")
    void clearBothAddresses() {
        assertInvalid(
                () -> merge(
                        currentCafe(),
                        """
                        {
                            "address": null,
                            "roadAddress": null
                        }
                        """
                )
        );
    }

    // ==================================================
    // 위치 좌표 병합
    // ==================================================

    @Test
    @DisplayName("위도만 변경하면 기존 경도를 유지한다")
    void mergeLatitudeOnly() {
        var result = merge(
                currentCafe(),
                "{\"location\":{\"lat\":37.6}}"
        );

        assertEquals(
                new Location(37.6, 127.037),
                result.location()
        );
    }

    @Test
    @DisplayName("경도만 변경하면 기존 위도를 유지한다")
    void mergeLongitudeOnly() {
        var result = merge(
                currentCafe(),
                "{\"location\":{\"lng\":127.1}}"
        );

        assertEquals(
                new Location(37.561, 127.1),
                result.location()
        );
    }

    @Test
    @DisplayName("위도와 경도를 동시에 변경할 수 있다")
    void mergeBothCoordinates() {
        var result = merge(
                currentCafe(),
                """
                {
                    "location": {
                        "lat": 37.6,
                        "lng": 127.1
                    }
                }
                """
        );

        assertEquals(
                new Location(37.6, 127.1),
                result.location()
        );
    }

    // ==================================================
    // 영업시간 병합
    // ==================================================

    @Test
    @DisplayName("특정 요일만 변경하고 나머지 요일은 유지한다")
    void mergeBusinessHours() {
        var result = merge(
                currentCafe(),
                """
                {
                    "spaceInfo": {
                        "businessHours": {
                            "mon": "10:00-23:00"
                        }
                    }
                }
                """
        );

        var hours = result.spaceInfo().businessHours();

        assertEquals("10:00-23:00", hours.get("mon"));
        assertEquals("10:00-23:00", hours.get("sat"));
        assertEquals("CLOSED", hours.get("sun"));
    }

    @Test
    @DisplayName("특정 요일에 null을 전달하면 해당 요일만 제거한다")
    void removeWeekday() {
        var result = merge(
                currentCafe(),
                """
                {
                    "spaceInfo": {
                        "businessHours": {
                            "mon": null
                        }
                    }
                }
                """
        );

        var hours = result.spaceInfo().businessHours();

        assertFalse(hours.containsKey("mon"));
        assertEquals("10:00-23:00", hours.get("sat"));
        assertEquals("CLOSED", hours.get("sun"));
    }

    @Test
    @DisplayName("영업시간 전체를 제거할 수 있다")
    void clearBusinessHours() {
        var result = merge(
                currentCafe(),
                "{\"spaceInfo\":{\"businessHours\":null}}"
        );

        assertNull(result.spaceInfo().businessHours());
        assertEquals(48, result.spaceInfo().seatCount());
    }

    @Test
    @DisplayName("새로운 요일의 익일 영업시간을 추가할 수 있다")
    void addOvernightBusinessHours() {
        var result = merge(
                currentCafe(),
                """
                {
                    "spaceInfo": {
                        "businessHours": {
                            "fri": "22:00-02:00"
                        }
                    }
                }
                """
        );

        var hours = result.spaceInfo().businessHours();

        assertEquals("22:00-02:00", hours.get("fri"));
        assertEquals("09:00-22:00", hours.get("mon"));
    }

    @Test
    @DisplayName("모든 요일을 제거하면 영업시간은 null이 된다")
    void removeAllWeekdays() {
        var result = merge(
                currentCafe(),
                """
                {
                    "spaceInfo": {
                        "businessHours": {
                            "mon": null,
                            "sat": null,
                            "sun": null
                        }
                    }
                }
                """
        );

        assertNull(result.spaceInfo().businessHours());
    }

    // ==================================================
    // 좌석 구성 병합
    // ==================================================

    @Test
    @DisplayName("전체 좌석 수와 구성을 동시에 변경한다")
    void mergeAllSeats() {
        var result = merge(
                currentCafe(),
                """
                {
                    "spaceInfo": {
                        "seatCount": 60,
                        "seatComposition": {
                            "singleSeatCount": 12,
                            "doubleSeatCount": 20,
                            "fourSeatCount": 24,
                            "groupSeatCount": 4
                        }
                    }
                }
                """
        );

        assertEquals(60, result.spaceInfo().seatCount());

        assertEquals(
                new SeatComposition(12, 20, 24, 4),
                result.spaceInfo().seatComposition()
        );
    }

    @Test
    @DisplayName("전체 좌석 수만 줄여 기존 구성을 초과하면 실패한다")
    void rejectReducedSeatCount() {
        assertInvalid(
                () -> merge(
                        currentCafe(),
                        "{\"spaceInfo\":{\"seatCount\":20}}"
                )
        );
    }

    @Test
    @DisplayName("전체 좌석 수와 기존 구성 합계가 다르면 실패한다")
    void rejectMismatchedSeatCount() {
        assertInvalid(
                () -> merge(
                        currentCafe(),
                        "{\"spaceInfo\":{\"seatCount\":60}}"
                )
        );
    }

    @Test
    @DisplayName("일부 좌석 구성 변경 시 나머지 구성을 유지한다")
    void mergePartialSeatComposition() {
        var result = merge(
                currentCafe(),
                """
                {
                    "spaceInfo": {
                        "seatComposition": {
                            "singleSeatCount": 12,
                            "doubleSeatCount": 20
                        }
                    }
                }
                """
        );

        assertEquals(
                new SeatComposition(12, 20, 12, 4),
                result.spaceInfo().seatComposition()
        );
    }

    @Test
    @DisplayName("병합 후 좌석 구성 합계가 초과하면 실패한다")
    void rejectExcessiveSeatComposition() {
        assertInvalid(
                () -> merge(
                        currentCafe(),
                        """
                        {
                            "spaceInfo": {
                                "seatComposition": {
                                    "singleSeatCount": 30
                                }
                            }
                        }
                        """
                )
        );
    }

    @Test
    @DisplayName("특정 좌석 구성만 제거할 수 있다")
    void clearSingleSeatComposition() {
        var result = merge(
                currentCafe(),
                """
                {
                    "spaceInfo": {
                        "seatComposition": {
                            "singleSeatCount": null
                        }
                    }
                }
                """
        );

        assertEquals(
                new SeatComposition(null, 16, 12, 4),
                result.spaceInfo().seatComposition()
        );
    }

    @Test
    @DisplayName("좌석 구성 전체를 제거할 수 있다")
    void clearSeatComposition() {
        var result = merge(
                currentCafe(),
                "{\"spaceInfo\":{\"seatComposition\":null}}"
        );

        assertNull(result.spaceInfo().seatComposition());
        assertEquals(48, result.spaceInfo().seatCount());
    }

    @Test
    @DisplayName("전체 좌석 수를 제거해도 좌석 구성은 유지한다")
    void clearTotalSeatCount() {
        var result = merge(
                currentCafe(),
                "{\"spaceInfo\":{\"seatCount\":null}}"
        );

        assertNull(result.spaceInfo().seatCount());

        assertEquals(
                new SeatComposition(16, 16, 12, 4),
                result.spaceInfo().seatComposition()
        );
    }

    // ==================================================
    // 편의시설 병합
    // ==================================================

    @Test
    @DisplayName("Wi-Fi만 수정하면 나머지 편의시설은 유지한다")
    void mergeWifiOnly() {
        var result = merge(
                currentCafe(),
                "{\"spaceInfo\":{\"wifiType\":\"OPEN\"}}"
        );

        assertEquals(
                CafeWifiType.OPEN,
                result.spaceInfo().wifiType()
        );

        assertEquals(
                CafeOutletType.PARTIAL,
                result.spaceInfo().outletType()
        );

        assertEquals(
                CafeNoiseLevel.QUIET,
                result.spaceInfo().noiseLevel()
        );
    }

    @Test
    @DisplayName("편의시설 정보를 동시에 변경할 수 있다")
    void mergeFacilities() {
        var result = merge(
                currentCafe(),
                """
                {
                    "spaceInfo": {
                        "outletType": "ALL",
                        "wifiType": "OPEN",
                        "noiseLevel": "NORMAL"
                    }
                }
                """
        );

        assertEquals(
                CafeOutletType.ALL,
                result.spaceInfo().outletType()
        );

        assertEquals(
                CafeWifiType.OPEN,
                result.spaceInfo().wifiType()
        );

        assertEquals(
                CafeNoiseLevel.NORMAL,
                result.spaceInfo().noiseLevel()
        );
    }

    @Test
    @DisplayName("편의시설에 null을 전달하면 정보를 제거한다")
    void clearFacilities() {
        var result = merge(
                currentCafe(),
                """
                {
                    "spaceInfo": {
                        "outletType": null,
                        "wifiType": null,
                        "noiseLevel": null
                    }
                }
                """
        );

        assertNull(result.spaceInfo().outletType());
        assertNull(result.spaceInfo().wifiType());
        assertNull(result.spaceInfo().noiseLevel());
    }

    // ==================================================
    // 방문 목적 병합
    // ==================================================

    @Test
    @DisplayName("방문 목적 배열은 기존 값을 교체한다")
    void replaceVisitPurposes() {
        var result = merge(
                currentCafe(),
                """
                {
                    "spaceInfo": {
                        "visitPurposes": [
                            "REST",
                            "CONVERSATION"
                        ]
                    }
                }
                """
        );

        assertEquals(
                List.of(
                        CafeVisitPurpose.REST,
                        CafeVisitPurpose.CONVERSATION
                ),
                result.spaceInfo().visitPurposes()
        );
    }

    @Test
    @DisplayName("방문 목적 중복 제거 및 순서 유지")
    void deduplicateVisitPurposes() {
        var result = merge(
                currentCafe(),
                """
                {
                    "spaceInfo": {
                        "visitPurposes": [
                            "REST",
                            "WORK",
                            "REST"
                        ]
                    }
                }
                """
        );

        assertEquals(
                List.of(
                        CafeVisitPurpose.REST,
                        CafeVisitPurpose.WORK
                ),
                result.spaceInfo().visitPurposes()
        );
    }

    @Test
    @DisplayName("빈 배열을 전달하면 방문 목적을 비운다")
    void emptyVisitPurposes() {
        var result = merge(
                currentCafe(),
                "{\"spaceInfo\":{\"visitPurposes\":[]}}"
        );

        assertEquals(
                List.of(),
                result.spaceInfo().visitPurposes()
        );
    }

    @Test
    @DisplayName("null을 전달하면 방문 목적 정보를 제거한다")
    void clearVisitPurposes() {
        var result = merge(
                currentCafe(),
                "{\"spaceInfo\":{\"visitPurposes\":null}}"
        );

        assertNull(result.spaceInfo().visitPurposes());
    }

    // ==================================================
    // 기존 공간 정보 및 데이터 보존
    // ==================================================

    @Test
    @DisplayName("공간 정보가 없는 기존 카페에도 정보를 추가할 수 있다")
    void mergeMissingSpaceInfo() {
        var current = currentCafe();

        var withoutSpaceInfo =
                new AdminCafeCreateRequest(
                        current.name(),
                        current.phoneNumber(),
                        current.address(),
                        current.roadAddress(),
                        current.detailAddress(),
                        current.location(),
                        null
                );

        var result = merge(
                withoutSpaceInfo,
                "{\"spaceInfo\":{\"seatCount\":30}}"
        );

        assertNotNull(result.spaceInfo());
        assertEquals(30, result.spaceInfo().seatCount());
        assertNull(result.spaceInfo().businessHours());
    }

    @Test
    @DisplayName("PATCH 병합은 기존 영업시간 데이터를 변경하지 않는다")
    void preserveOriginalBusinessHours() {
        var current = currentCafe();

        var result = merge(
                current,
                """
                {
                    "spaceInfo": {
                        "businessHours": {
                            "mon": "10:00-23:00"
                        }
                    }
                }
                """
        );

        assertEquals(
                "09:00-22:00",
                current.spaceInfo()
                        .businessHours().get("mon")
        );

        assertEquals(
                "10:00-23:00",
                result.spaceInfo()
                        .businessHours().get("mon")
        );
    }

    @Test
    @DisplayName("잘못된 병합 결과는 기존 데이터를 변경하지 않는다")
    void preserveOriginalOnFailure() {
        var current = currentCafe();

        assertInvalid(
                () -> merge(
                        current,
                        "{\"spaceInfo\":{\"seatCount\":10}}"
                )
        );

        assertEquals(
                48,
                current.spaceInfo().seatCount()
        );

        assertEquals(
                new SeatComposition(16, 16, 12, 4),
                current.spaceInfo().seatComposition()
        );
    }

    // ==================================================
    // 최종 유효성 검증
    // ==================================================

    @Test
    @DisplayName("병합 후 기존 필수 위치 정보가 없으면 실패한다")
    void rejectIncompleteLegacyLocation() {
        var current = currentCafe();

        var withoutLocation =
                new AdminCafeCreateRequest(
                        current.name(),
                        current.phoneNumber(),
                        current.address(),
                        current.roadAddress(),
                        current.detailAddress(),
                        null,
                        current.spaceInfo()
                );

        assertInvalid(
                () -> merge(
                        withoutLocation,
                        "{\"name\":\"빈틈 수정 카페\"}"
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\":null}",
            "{\"name\":\"   \"}",
            "{\"status\":\"INACTIVE\"}",
            "{\"location\":{\"lat\":91}}",
            "{\"spaceInfo\":{\"seatCount\":1.5}}",
            "{\"spaceInfo\":{\"wifiType\":\"INVALID\"}}"
    })
    @DisplayName("잘못된 PATCH 요청은 병합 전에 차단한다")
    void rejectInvalidPatch(String json) {
        assertInvalid(
                () -> merge(currentCafe(), json)
        );
    }

    // ==================================================
    // 공통 테스트 데이터
    // ==================================================

    private AdminCafeCreateRequest currentCafe() {
        return new AdminCafeCreateRequest(
                "빈틈 카페 왕십리점",
                "02-1234-5678",
                "서울특별시 성동구 행당동",
                "서울특별시 성동구 왕십리로 200",
                "2층",
                new Location(37.561, 127.037),
                new SpaceInfo(
                        new LinkedHashMap<>(
                                Map.of(
                                        "mon", "09:00-22:00",
                                        "sat", "10:00-23:00",
                                        "sun", "CLOSED"
                                )
                        ),
                        "TABLE",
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
    }

    private AdminCafeCreateRequest merge(
            AdminCafeCreateRequest current,
            String json
    ) {
        return merger.merge(
                current,
                new AdminCafeUpdateRequest(
                        jsonMapper.readTree(json)
                )
        );
    }

    private void assertInvalid(Runnable action) {
        BusinessException exception = assertThrows(
                BusinessException.class,
                action::run
        );

        assertEquals(
                ErrorCode.INVALID_INPUT_VALUE,
                exception.getErrorCode()
        );
    }
}
