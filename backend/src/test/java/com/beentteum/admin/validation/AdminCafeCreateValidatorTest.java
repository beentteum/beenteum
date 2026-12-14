
package com.beentteum.admin.validation;

import com.beentteum.admin.model.CafeVisitPurpose;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.junit.jupiter.api.Assertions.*;

class AdminCafeCreateValidatorTest {

    private static ValidatorFactory validatorFactory;
    private static AdminCafeCreateValidator validator;

    private static final JsonMapper JSON_MAPPER =
            JsonMapper.builder().build();

    @BeforeAll
    static void setUp() {
        validatorFactory =
                Validation.buildDefaultValidatorFactory();

        validator = new AdminCafeCreateValidator(
                new AdminCafePatchValidator(),
                new AdminCafeValidator(),
                validatorFactory.getValidator(),
                JSON_MAPPER
        );
    }

    @AfterAll
    static void tearDown() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    // ==================================================
    // 정상 등록 요청
    // ==================================================

    @Test
    @DisplayName("정상 등록 요청을 DTO로 변환한다")
    void validCreateRequest() {
        var result =
                validator.validateAndConvert(validBody());

        assertEquals("빈틈 테스트 카페", result.name());
        assertEquals("02-1234-5678", result.phoneNumber());
        assertEquals(37.561, result.location().lat());
        assertEquals(127.037, result.location().lng());
        assertEquals(48, result.spaceInfo().seatCount());

        assertEquals(
                "09:00-22:00",
                result.spaceInfo().businessHours().get("mon")
        );
    }

    @Test
    @DisplayName("공간 정보는 생략할 수 있다")
    void optionalSpaceInfo() {
        var body = validBody();
        body.remove("spaceInfo");

        var result = validator.validateAndConvert(body);

        assertNull(result.spaceInfo());
    }

    @Test
    @DisplayName("공간 정보 전체의 null을 허용한다")
    void nullSpaceInfo() {
        var body = validBody();
        body.putNull("spaceInfo");

        var result = validator.validateAndConvert(body);

        assertNull(result.spaceInfo());
    }

    @Test
    @DisplayName("공백 문자열을 정규화한다")
    void normalizeStrings() {
        var body = validBody();

        body.put("name", "  빈틈 카페  ");
        body.put("phoneNumber", "   ");

        var result = validator.validateAndConvert(body);

        assertEquals("빈틈 카페", result.name());
        assertNull(result.phoneNumber());
    }

    @Test
    @DisplayName("방문 목적 중복을 제거한다")
    void normalizeVisitPurposes() {
        var body = validBody();

        var spaceInfo = (ObjectNode) body.get("spaceInfo");

        spaceInfo.set(
                "visitPurposes",
                JSON_MAPPER.readTree(
                        "[\"STUDY\",\"WORK\",\"STUDY\"]"
                )
        );

        var result = validator.validateAndConvert(body);

        assertEquals(
                List.of(
                        CafeVisitPurpose.STUDY,
                        CafeVisitPurpose.WORK
                ),
                result.spaceInfo().visitPurposes()
        );
    }

    // ==================================================
    // 요청 객체 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "null",
            "[]",
            "{}",
            "123",
            "\"invalid\""
    })
    @DisplayName("잘못된 등록 요청 객체를 차단한다")
    void invalidBody(String json) {
        assertInvalid(
                () -> validator.validateAndConvert(
                        JSON_MAPPER.readTree(json)
                )
        );
    }

    @Test
    @DisplayName("Java null 요청을 차단한다")
    void nullBody() {
        assertInvalid(
                () -> validator.validateAndConvert(null)
        );
    }

    // ==================================================
    // 필수 정보 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "name",
            "location"
    })
    @DisplayName("필수 정보 누락을 차단한다")
    void missingRequiredField(String field) {
        var body = validBody();
        body.remove(field);

        assertInvalid(
                () -> validator.validateAndConvert(body)
        );
    }

    @Test
    @DisplayName("주소가 모두 누락되면 실패한다")
    void missingAddress() {
        var body = validBody();

        body.remove("address");
        body.remove("roadAddress");

        assertInvalid(
                () -> validator.validateAndConvert(body)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "lat",
            "lng"
    })
    @DisplayName("좌표 일부 누락을 차단한다")
    void missingCoordinate(String field) {
        var body = validBody();

        var location = (ObjectNode) body.get("location");
        location.remove(field);

        assertInvalid(
                () -> validator.validateAndConvert(body)
        );
    }

    // ==================================================
    // 허용되지 않은 필드 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "cafeId",
            "status",
            "registrationStatus",
            "updatedBy",
            "createdAt",
            "updatedAt",
            "unknownField"
    })
    @DisplayName("클라이언트가 지정할 수 없는 필드를 차단한다")
    void forbiddenFields(String field) {
        var body = validBody();
        body.put(field, "invalid");

        assertInvalid(
                () -> validator.validateAndConvert(body)
        );
    }

    // ==================================================
    // JSON 자료형 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "\"48\"",
            "48.5",
            "true",
            "-1",
            "2147483648",
            "[]"
    })
    @DisplayName("잘못된 좌석 수 자료형 및 범위를 차단한다")
    void invalidSeatCount(String json) {
        var body = validBody();

        var spaceInfo = (ObjectNode) body.get("spaceInfo");

        spaceInfo.set(
                "seatCount",
                JSON_MAPPER.readTree(json)
        );

        assertInvalid(
                () -> validator.validateAndConvert(body)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0",
            "true",
            "\"INVALID\"",
            "[]"
    })
    @DisplayName("잘못된 Wi-Fi 유형을 차단한다")
    void invalidWifiType(String json) {
        var body = validBody();

        var spaceInfo = (ObjectNode) body.get("spaceInfo");

        spaceInfo.set(
                "wifiType",
                JSON_MAPPER.readTree(json)
        );

        assertInvalid(
                () -> validator.validateAndConvert(body)
        );
    }

    @Test
    @DisplayName("숫자 카페명을 문자열로 자동 변환하지 않는다")
    void numericName() {
        var body = validBody();
        body.put("name", 123);

        assertInvalid(
                () -> validator.validateAndConvert(body)
        );
    }

    @Test
    @DisplayName("문자열 좌표를 숫자로 자동 변환하지 않는다")
    void stringCoordinate() {
        var body = validBody();

        var location = (ObjectNode) body.get("location");
        location.put("lat", "37.561");

        assertInvalid(
                () -> validator.validateAndConvert(body)
        );
    }

    // ==================================================
    // 복합 유효성 검증
    // ==================================================

    @Test
    @DisplayName("좌석 구성 합계가 일치하지 않으면 실패한다")
    void mismatchedSeats() {
        var body = validBody();

        var spaceInfo = (ObjectNode) body.get("spaceInfo");
        spaceInfo.put("seatCount", 60);

        assertInvalid(
                () -> validator.validateAndConvert(body)
        );
    }

    @Test
    @DisplayName("신규 등록 시 특정 요일의 null은 차단한다")
    void nullWeekday() {
        var body = validBody();

        var spaceInfo = (ObjectNode) body.get("spaceInfo");
        var hours = (ObjectNode) spaceInfo.get("businessHours");

        hours.putNull("mon");

        assertInvalid(
                () -> validator.validateAndConvert(body)
        );
    }

    @Test
    @DisplayName("검증 과정에서 원본 JSON을 변경하지 않는다")
    void preserveOriginalBody() {
        var body = validBody();
        body.putNull("spaceInfo");

        var original = body.deepCopy();

        validator.validateAndConvert(body);

        assertEquals(original, body);
    }

    // ==================================================
    // 공통 테스트 데이터
    // ==================================================

    private ObjectNode validBody() {
        return (ObjectNode) JSON_MAPPER.readTree("""
                {
                    "name": "빈틈 테스트 카페",
                    "phoneNumber": "02-1234-5678",
                    "address": "서울특별시 성동구 행당동",
                    "roadAddress": "서울특별시 성동구 왕십리로 200",
                    "detailAddress": "2층",
                    "location": {
                        "lat": 37.561,
                        "lng": 127.037
                    },
                    "spaceInfo": {
                        "businessHours": {
                            "mon": "09:00-22:00",
                            "sun": "CLOSED"
                        },
                        "seatType": "TABLE",
                        "seatCount": 48,
                        "seatComposition": {
                            "singleSeatCount": 16,
                            "doubleSeatCount": 16,
                            "fourSeatCount": 12,
                            "groupSeatCount": 4
                        },
                        "outletType": "PARTIAL",
                        "wifiType": "PASSWORD_REQUIRED",
                        "noiseLevel": "QUIET",
                        "visitPurposes": ["STUDY", "WORK"]
                    }
                }
                """);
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
