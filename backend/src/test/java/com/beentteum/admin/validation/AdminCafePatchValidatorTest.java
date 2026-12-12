
package com.beentteum.admin.validation;

import com.beentteum.admin.dto.AdminCafeUpdateRequest;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class AdminCafePatchValidatorTest {

    private final AdminCafePatchValidator validator =
            new AdminCafePatchValidator();

    private final JsonMapper jsonMapper =
            JsonMapper.builder().build();

    // ==================================================
    // PATCH 요청 객체 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "null",
            "[]",
            "123",
            "\"text\"",
            "{}"
    })
    @DisplayName("잘못된 PATCH 요청 객체는 허용하지 않는다")
    void invalidRequestBody(String json) {
        JsonNode body = jsonMapper.readTree(json);

        assertInvalid(
                () -> new AdminCafeUpdateRequest(body)
        );
    }

    @Test
    @DisplayName("Java null 요청은 허용하지 않는다")
    void nullRequest() {
        assertInvalid(() -> validator.validate(null));
    }

    // ==================================================
    // 필드 미전송 및 null 구분
    // ==================================================

    @Test
    @DisplayName("미전송 필드와 명시적인 null을 구분한다")
    void distinguishMissingAndNull() {
        AdminCafeUpdateRequest request =
                request("""
                        {
                            "phoneNumber": null,
                            "name": "빈틈 카페"
                        }
                        """);

        assertTrue(request.hasField("phoneNumber"));
        assertTrue(request.isExplicitNull("phoneNumber"));
        assertTrue(request.getField("phoneNumber").isNull());

        assertFalse(request.hasField("address"));
        assertFalse(request.isExplicitNull("address"));
        assertNull(request.getField("address"));

        assertTrue(request.hasField("name"));
        assertFalse(request.isExplicitNull("name"));

        assertEquals(
                "빈틈 카페",
                request.getField("name").stringValue()
        );
    }

    @Test
    @DisplayName("중첩 필드의 미전송과 null을 구분한다")
    void distinguishNestedFields() {
        AdminCafeUpdateRequest request =
                request("""
                        {
                            "spaceInfo": {
                                "wifiType": null,
                                "seatCount": 48
                            }
                        }
                        """);

        assertTrue(
                request.hasNestedField("spaceInfo", "wifiType")
        );

        assertTrue(
                request.getNestedField(
                        "spaceInfo", "wifiType"
                ).isNull()
        );

        assertFalse(
                request.hasNestedField(
                        "spaceInfo", "outletType"
                )
        );

        assertNull(
                request.getNestedField(
                        "spaceInfo", "outletType"
                )
        );
    }

    // ==================================================
    // 정상 PATCH 요청
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\":\"빈틈 수정 카페\"}",
            "{\"phoneNumber\":\"02-9876-5432\"}",
            "{\"phoneNumber\":null}",
            "{\"address\":null}",
            "{\"roadAddress\":null}",
            "{\"detailAddress\":null}",
            "{\"location\":{\"lat\":37.561}}",
            "{\"location\":{\"lng\":127.037}}",
            "{\"location\":{\"lat\":-90,\"lng\":180}}",
            "{\"spaceInfo\":{\"seatCount\":48}}",
            "{\"spaceInfo\":{\"seatCount\":0}}",
            "{\"spaceInfo\":{\"seatCount\":2147483647}}",
            "{\"spaceInfo\":{\"seatCount\":null}}",
            "{\"spaceInfo\":{\"seatType\":\"TABLE\"}}",
            "{\"spaceInfo\":{\"seatType\":null}}",
            "{\"spaceInfo\":{\"outletType\":\"ALL\"}}",
            "{\"spaceInfo\":{\"outletType\":null}}",
            "{\"spaceInfo\":{\"wifiType\":\"OPEN\"}}",
            "{\"spaceInfo\":{\"wifiType\":null}}",
            "{\"spaceInfo\":{\"noiseLevel\":\"QUIET\"}}",
            "{\"spaceInfo\":{\"noiseLevel\":null}}",
            "{\"spaceInfo\":{\"visitPurposes\":[\"STUDY\",\"WORK\"]}}",
            "{\"spaceInfo\":{\"visitPurposes\":[]}}",
            "{\"spaceInfo\":{\"visitPurposes\":null}}",
            "{\"spaceInfo\":{\"businessHours\":{\"mon\":\"09:00-22:00\"}}}",
            "{\"spaceInfo\":{\"businessHours\":{\"sat\":\"22:00-02:00\"}}}",
            "{\"spaceInfo\":{\"businessHours\":{\"sun\":\"CLOSED\"}}}",
            "{\"spaceInfo\":{\"businessHours\":{\"mon\":null}}}",
            "{\"spaceInfo\":{\"businessHours\":null}}",
            "{\"spaceInfo\":{\"seatComposition\":{\"singleSeatCount\":16}}}",
            "{\"spaceInfo\":{\"seatComposition\":{\"singleSeatCount\":null}}}",
            "{\"spaceInfo\":{\"seatComposition\":null}}"
    })
    @DisplayName("허용된 PATCH 요청은 검증을 통과한다")
    void validPatchRequest(String json) {
        assertDoesNotThrow(
                () -> validator.validate(request(json))
        );
    }

    // ==================================================
    // 수정 불가능한 필드
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"cafeId\":\"100\"}",
            "{\"status\":\"INACTIVE\"}",
            "{\"registrationStatus\":\"COMPLETED\"}",
            "{\"updatedBy\":1}",
            "{\"createdAt\":\"2026-12-01T00:00:00Z\"}",
            "{\"updatedAt\":\"2026-12-07T00:00:00Z\"}",
            "{\"images\":[]}",
            "{\"unknownField\":\"value\"}",
            "{\"location\":{\"latitude\":37.5}}",
            "{\"spaceInfo\":{\"outletAvailable\":true}}",
            "{\"spaceInfo\":{\"wifiAvailable\":true}}",
            "{\"spaceInfo\":{\"unknownField\":1}}",
            "{\"spaceInfo\":{\"seatComposition\":{\"unknownCount\":1}}}"
    })
    @DisplayName("수정할 수 없는 필드는 차단한다")
    void forbiddenFields(String json) {
        assertInvalid(
                () -> validator.validate(request(json))
        );
    }

    // ==================================================
    // 문자열 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\":null}",
            "{\"name\":\"\"}",
            "{\"name\":\"   \"}",
            "{\"name\":123}",
            "{\"name\":true}",
            "{\"name\":[]}",
            "{\"phoneNumber\":\"abc\"}",
            "{\"phoneNumber\":12345678}",
            "{\"address\":123}",
            "{\"roadAddress\":true}",
            "{\"detailAddress\":[]}",
            "{\"spaceInfo\":{\"seatType\":123}}"
    })
    @DisplayName("잘못된 문자열 및 연락처를 차단한다")
    void invalidStringFields(String json) {
        assertInvalid(
                () -> validator.validate(request(json))
        );
    }

    @Test
    @DisplayName("카페명 최대 길이를 검증한다")
    void nameLength() {
        assertDoesNotThrow(
                () -> validator.validate(
                        request(
                                "{\"name\":\""
                                        + "a".repeat(200)
                                        + "\"}"
                        )
                )
        );

        assertInvalid(
                () -> validator.validate(
                        request(
                                "{\"name\":\""
                                        + "a".repeat(201)
                                        + "\"}"
                        )
                )
        );
    }

    @Test
    @DisplayName("좌석 유형 최대 길이를 검증한다")
    void seatTypeLength() {
        assertInvalid(
                () -> validator.validate(
                        request(
                                "{\"spaceInfo\":{\"seatType\":\""
                                        + "a".repeat(101)
                                        + "\"}}"
                        )
                )
        );
    }

    // ==================================================
    // 위치 좌표 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"location\":null}",
            "{\"location\":[]}",
            "{\"location\":\"invalid\"}",
            "{\"location\":{\"lat\":null}}",
            "{\"location\":{\"lng\":null}}",
            "{\"location\":{\"lat\":\"37.5\"}}",
            "{\"location\":{\"lng\":true}}",
            "{\"location\":{\"lat\":91}}",
            "{\"location\":{\"lat\":-91}}",
            "{\"location\":{\"lng\":181}}",
            "{\"location\":{\"lng\":-181}}"
    })
    @DisplayName("잘못된 위치 수정 요청을 차단한다")
    void invalidLocation(String json) {
        assertInvalid(
                () -> validator.validate(request(json))
        );
    }

    // ==================================================
    // 좌석 및 정수 자료형 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"spaceInfo\":{\"seatCount\":-1}}",
            "{\"spaceInfo\":{\"seatCount\":1.5}}",
            "{\"spaceInfo\":{\"seatCount\":\"48\"}}",
            "{\"spaceInfo\":{\"seatCount\":true}}",
            "{\"spaceInfo\":{\"seatCount\":2147483648}}",
            "{\"spaceInfo\":{\"seatComposition\":[]}}",
            "{\"spaceInfo\":{\"seatComposition\":{\"singleSeatCount\":-1}}}",
            "{\"spaceInfo\":{\"seatComposition\":{\"doubleSeatCount\":2.5}}}",
            "{\"spaceInfo\":{\"seatComposition\":{\"fourSeatCount\":\"12\"}}}",
            "{\"spaceInfo\":{\"seatComposition\":{\"groupSeatCount\":2147483648}}}"
    })
    @DisplayName("잘못된 좌석 수 및 자료형을 차단한다")
    void invalidSeats(String json) {
        assertInvalid(
                () -> validator.validate(request(json))
        );
    }

    // ==================================================
    // 영업시간 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"spaceInfo\":{\"businessHours\":[]}}",
            "{\"spaceInfo\":{\"businessHours\":\"09:00-22:00\"}}",
            "{\"spaceInfo\":{\"businessHours\":{\"monday\":\"09:00-22:00\"}}}",
            "{\"spaceInfo\":{\"businessHours\":{\"mon\":123}}}",
            "{\"spaceInfo\":{\"businessHours\":{\"mon\":\"09:00-09:00\"}}}",
            "{\"spaceInfo\":{\"businessHours\":{\"mon\":\"25:00-22:00\"}}}",
            "{\"spaceInfo\":{\"businessHours\":{\"mon\":\"09:00-24:00\"}}}",
            "{\"spaceInfo\":{\"businessHours\":{\"mon\":\"09:00-\"}}}",
            "{\"spaceInfo\":{\"businessHours\":{\"mon\":\"\"}}}"
    })
    @DisplayName("잘못된 영업시간을 차단한다")
    void invalidBusinessHours(String json) {
        assertInvalid(
                () -> validator.validate(request(json))
        );
    }

    // ==================================================
    // Enum 및 방문 목적 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"spaceInfo\":{\"outletType\":\"INVALID\"}}",
            "{\"spaceInfo\":{\"outletType\":true}}",
            "{\"spaceInfo\":{\"wifiType\":\"INVALID\"}}",
            "{\"spaceInfo\":{\"wifiType\":1}}",
            "{\"spaceInfo\":{\"noiseLevel\":\"INVALID\"}}",
            "{\"spaceInfo\":{\"noiseLevel\":[]}}",
            "{\"spaceInfo\":{\"visitPurposes\":\"STUDY\"}}",
            "{\"spaceInfo\":{\"visitPurposes\":[null]}}",
            "{\"spaceInfo\":{\"visitPurposes\":[1]}}",
            "{\"spaceInfo\":{\"visitPurposes\":[\"INVALID\"]}}"
    })
    @DisplayName("잘못된 Enum 및 방문 목적을 차단한다")
    void invalidEnums(String json) {
        assertInvalid(
                () -> validator.validate(request(json))
        );
    }

    // ==================================================
    // 공간 정보 객체 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"spaceInfo\":null}",
            "{\"spaceInfo\":[]}",
            "{\"spaceInfo\":\"invalid\"}",
            "{\"spaceInfo\":123}"
    })
    @DisplayName("잘못된 공간 정보 객체를 차단한다")
    void invalidSpaceInfo(String json) {
        assertInvalid(
                () -> validator.validate(request(json))
        );
    }

    // ==================================================
    // 공통 메서드
    // ==================================================

    private AdminCafeUpdateRequest request(String json) {
        return new AdminCafeUpdateRequest(
                jsonMapper.readTree(json)
        );
    }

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
