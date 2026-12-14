
package com.beentteum.admin.validation;

import com.beentteum.admin.dto.AdminCafeUpdateRequest;
import com.beentteum.admin.model.CafeNoiseLevel;
import com.beentteum.admin.model.CafeOutletType;
import com.beentteum.admin.model.CafeVisitPurpose;
import com.beentteum.admin.model.CafeWifiType;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * 관리자 카페 PATCH 요청의 허용 필드 및 자료형 검증.
 */
@Component
public class AdminCafePatchValidator {

    private static final Set<String> ROOT_FIELDS = Set.of(
            "name",
            "phoneNumber",
            "address",
            "roadAddress",
            "detailAddress",
            "location",
            "spaceInfo"
    );

    private static final Set<String> LOCATION_FIELDS = Set.of(
            "lat",
            "lng"
    );

    private static final Set<String> SPACE_INFO_FIELDS = Set.of(
            "businessHours",
            "seatType",
            "seatCount",
            "seatComposition",
            "outletType",
            "wifiType",
            "noiseLevel",
            "visitPurposes"
    );

    private static final Set<String> SEAT_COMPOSITION_FIELDS = Set.of(
            "singleSeatCount",
            "doubleSeatCount",
            "fourSeatCount",
            "groupSeatCount"
    );

    private static final Set<String> WEEKDAY_FIELDS = Set.of(
            "mon", "tue", "wed", "thu", "fri", "sat", "sun"
    );

    private static final Pattern PHONE_PATTERN = Pattern.compile(
            "^(?:\\+82[- ]?)?0?\\d{1,3}[- ]?\\d{3,4}[- ]?\\d{4}$"
    );

    private static final Pattern BUSINESS_HOURS_PATTERN = Pattern.compile(
            "^([01]\\d|2[0-3]):[0-5]\\d-"
                    + "([01]\\d|2[0-3]):[0-5]\\d$"
    );

    /**
     * PATCH 요청 전체 검증.
     */
    public void validate(AdminCafeUpdateRequest request) {
        if (request == null) {
            throw invalid("수정 요청은 필수입니다.");
        }

        JsonNode body = request.body();

        validateAllowedFields(body, ROOT_FIELDS, "");

        validateString(body.get("name"), "name", false, 200);
        validatePhoneNumber(body.get("phoneNumber"));

        validateString(body.get("address"), "address", true, null);
        validateString(body.get("roadAddress"), "roadAddress", true, null);
        validateString(body.get("detailAddress"), "detailAddress", true, null);

        validateLocation(body.get("location"));
        validateSpaceInfo(body.get("spaceInfo"));
    }

    /**
     * 카페 위치 수정 정보 검증.
     */
    private void validateLocation(JsonNode location) {
        if (location == null) {
            return;
        }

        validateObject(location, "location", false);

        validateAllowedFields(
                location,
                LOCATION_FIELDS,
                "location."
        );

        validateCoordinate(
                location.get("lat"),
                "location.lat",
                -90,
                90
        );

        validateCoordinate(
                location.get("lng"),
                "location.lng",
                -180,
                180
        );
    }

    /**
     * 카페 공간 수정 정보 검증.
     */
    private void validateSpaceInfo(JsonNode spaceInfo) {
        if (spaceInfo == null) {
            return;
        }

        validateObject(spaceInfo, "spaceInfo", false);

        validateAllowedFields(
                spaceInfo,
                SPACE_INFO_FIELDS,
                "spaceInfo."
        );

        validateBusinessHours(spaceInfo.get("businessHours"));

        validateString(
                spaceInfo.get("seatType"),
                "spaceInfo.seatType",
                true,
                100
        );

        validateInteger(
                spaceInfo.get("seatCount"),
                "spaceInfo.seatCount"
        );

        validateSeatComposition(
                spaceInfo.get("seatComposition")
        );

        validateEnum(
                spaceInfo.get("outletType"),
                "spaceInfo.outletType",
                CafeOutletType.class
        );

        validateEnum(
                spaceInfo.get("wifiType"),
                "spaceInfo.wifiType",
                CafeWifiType.class
        );

        validateEnum(
                spaceInfo.get("noiseLevel"),
                "spaceInfo.noiseLevel",
                CafeNoiseLevel.class
        );

        validateVisitPurposes(
                spaceInfo.get("visitPurposes")
        );
    }

    /**
     * 요일별 영업시간 검증.
     */
    private void validateBusinessHours(JsonNode businessHours) {
        if (businessHours == null || businessHours.isNull()) {
            return;
        }

        validateObject(
                businessHours,
                "spaceInfo.businessHours",
                true
        );

        validateAllowedFields(
                businessHours,
                WEEKDAY_FIELDS,
                "spaceInfo.businessHours."
        );

        for (String weekday : WEEKDAY_FIELDS) {
            JsonNode hours = businessHours.get(weekday);

            if (hours == null || hours.isNull()) {
                continue;
            }

            if (!hours.isString()) {
                throw invalid(
                        "영업시간은 문자열이어야 합니다: " + weekday
                );
            }

            String value = hours.stringValue();

            if ("CLOSED".equals(value)) {
                continue;
            }

            if (!BUSINESS_HOURS_PATTERN.matcher(value).matches()) {
                throw invalid(
                        "영업시간 형식이 올바르지 않습니다: " + weekday
                );
            }

            if (value.substring(0, 5)
                    .equals(value.substring(6, 11))) {
                throw invalid(
                        "영업 시작 시간과 종료 시간은 같을 수 없습니다: "
                                + weekday
                );
            }
        }
    }

    /**
     * 좌석 구성 수정 정보 검증.
     */
    private void validateSeatComposition(JsonNode composition) {
        if (composition == null || composition.isNull()) {
            return;
        }

        validateObject(
                composition,
                "spaceInfo.seatComposition",
                true
        );

        validateAllowedFields(
                composition,
                SEAT_COMPOSITION_FIELDS,
                "spaceInfo.seatComposition."
        );

        for (String field : SEAT_COMPOSITION_FIELDS) {
            validateInteger(
                    composition.get(field),
                    "spaceInfo.seatComposition." + field
            );
        }
    }

    /**
     * 방문 목적은 배열이어야 하며,
     * 배열 내부에는 허용된 Enum 값만 포함할 수 있다.
     */
    private void validateVisitPurposes(JsonNode purposes) {
        if (purposes == null || purposes.isNull()) {
            return;
        }

        if (!purposes.isArray()) {
            throw invalid("방문 목적은 배열이어야 합니다.");
        }

        for (JsonNode purpose : purposes) {
            if (purpose == null || purpose.isNull()) {
                throw invalid(
                        "방문 목적에 null을 포함할 수 없습니다."
                );
            }

            validateEnum(
                    purpose,
                    "spaceInfo.visitPurposes",
                    CafeVisitPurpose.class
            );
        }
    }

    /**
     * 허용되지 않은 필드 차단.
     */
    private void validateAllowedFields(
            JsonNode object,
            Set<String> allowedFields,
            String prefix
    ) {
        for (String field : object.propertyNames()) {
            if (!allowedFields.contains(field)) {
                throw invalid(
                        "수정할 수 없는 필드입니다: " + prefix + field
                );
            }
        }
    }

    /**
     * JSON 객체 검증.
     */
    private void validateObject(
            JsonNode node,
            String field,
            boolean nullable
    ) {
        if (node == null) {
            return;
        }

        if (node.isNull()) {
            if (!nullable) {
                throw invalid(
                        field + "에는 null을 입력할 수 없습니다."
                );
            }

            return;
        }

        if (!node.isObject()) {
            throw invalid(
                    field + "는 JSON 객체여야 합니다."
            );
        }
    }

    /**
     * 문자열 자료형 및 길이 검증.
     */
    private void validateString(
            JsonNode node,
            String field,
            boolean nullable,
            Integer maxLength
    ) {
        if (node == null) {
            return;
        }

        if (node.isNull()) {
            if (!nullable) {
                throw invalid(
                        field + "에는 null을 입력할 수 없습니다."
                );
            }

            return;
        }

        if (!node.isString()) {
            throw invalid(
                    field + "는 문자열이어야 합니다."
            );
        }

        String value = node.stringValue().strip();

        if (!nullable && value.isEmpty()) {
            throw invalid(
                    field + "는 필수 입력값입니다."
            );
        }

        if (maxLength != null && value.length() > maxLength) {
            throw invalid(
                    field + "는 " + maxLength + "자 이하여야 합니다."
            );
        }
    }

    /**
     * 전화번호 형식 검증.
     */
    private void validatePhoneNumber(JsonNode node) {
        validateString(node, "phoneNumber", true, null);

        if (node == null || node.isNull()) {
            return;
        }

        String phone = node.stringValue().strip();

        if (!phone.isEmpty()
                && !PHONE_PATTERN.matcher(phone).matches()) {
            throw invalid(
                    "전화번호 형식이 올바르지 않습니다."
            );
        }
    }

    /**
     * 정수 자료형 및 허용 범위 검증.
     */
    private void validateInteger(
            JsonNode node,
            String field
    ) {
        if (node == null || node.isNull()) {
            return;
        }

        if (!node.isIntegralNumber()) {
            throw invalid(
                    field + "는 정수여야 합니다."
            );
        }

        if (!node.canConvertToInt()) {
            throw invalid(
                    field + "가 허용 범위를 초과했습니다."
            );
        }

        if (node.intValue() < 0) {
            throw invalid(
                    field + "는 0 이상이어야 합니다."
            );
        }
    }

    /**
     * 위치 좌표 자료형 및 범위 검증.
     */
    private void validateCoordinate(
            JsonNode node,
            String field,
            double min,
            double max
    ) {
        if (node == null) {
            return;
        }

        if (node.isNull() || !node.isNumber()) {
            throw invalid(
                    field + "는 숫자여야 합니다."
            );
        }

        double value = node.doubleValue();

        if (!Double.isFinite(value)
                || value < min
                || value > max) {
            throw invalid(
                    field + "의 범위가 올바르지 않습니다."
            );
        }
    }

    /**
     * 허용된 Enum 값 검증.
     */
    private <E extends Enum<E>> void validateEnum(
            JsonNode node,
            String field,
            Class<E> enumType
    ) {
        if (node == null || node.isNull()) {
            return;
        }

        if (!node.isString()) {
            throw invalid(
                    field + "는 문자열이어야 합니다."
            );
        }

        try {
            Enum.valueOf(enumType, node.stringValue());
        } catch (IllegalArgumentException e) {
            throw invalid(
                    field + "에 허용되지 않은 값이 입력되었습니다."
            );
        }
    }

    private BusinessException invalid(String message) {
        return new BusinessException(
                ErrorCode.INVALID_INPUT_VALUE,
                message
        );
    }
}
