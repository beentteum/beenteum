
package com.beentteum.admin.validation;

import com.beentteum.admin.dto.AdminCafeCreateRequest;
import com.beentteum.admin.dto.AdminCafeCreateRequest.Location;
import com.beentteum.admin.dto.AdminCafeCreateRequest.SpaceInfo;
import com.beentteum.admin.dto.AdminCafeCreateRequest.SeatComposition;
import com.beentteum.admin.model.CafeVisitPurpose;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 관리자 카페 등록 및 수정 요청의 복합 유효성 검증.
 */
@Component
public class AdminCafeValidator {

    private static final Set<String> ALLOWED_WEEKDAYS = Set.of(
            "mon", "tue", "wed", "thu", "fri", "sat", "sun"
    );

    private static final Pattern BUSINESS_HOURS_PATTERN =
            Pattern.compile(
                    "^([01]\\d|2[0-3]):[0-5]\\d-"
                    + "([01]\\d|2[0-3]):[0-5]\\d$"
            );

    /**
     * 신규 등록 요청의 복합 유효성 검증.
     */
    public void validateCreate(AdminCafeCreateRequest request) {
        if (request == null) {
            throw invalid("카페 등록 정보는 필수입니다.");
        }

        validateAddress(request.address(), request.roadAddress());
        validateLocation(request.location());
        validateSpaceInfo(request.spaceInfo());
    }

    /**
     * 지번 주소와 도로명 주소 중 하나 이상 필수.
     */
    public void validateAddress(String address, String roadAddress) {
        if (isBlank(address) && isBlank(roadAddress)) {
            throw invalid(
                    "도로명 주소 또는 지번 주소를 입력해 주세요."
            );
        }
    }

    /**
     * 좌표의 필수값, 유한값 및 범위 검증.
     */
    public void validateLocation(Location location) {
        if (location == null
                || location.lat() == null
                || location.lng() == null) {
            throw invalid("카페 위치 정보는 필수입니다.");
        }

        double lat = location.lat();
        double lng = location.lng();

        if (!Double.isFinite(lat) || lat < -90 || lat > 90) {
            throw invalid("위도 범위가 올바르지 않습니다.");
        }

        if (!Double.isFinite(lng) || lng < -180 || lng > 180) {
            throw invalid("경도 범위가 올바르지 않습니다.");
        }
    }

    /**
     * 카페 공간 정보 검증.
     */
    public void validateSpaceInfo(SpaceInfo spaceInfo) {
        if (spaceInfo == null) {
            return;
        }

        validateBusinessHours(spaceInfo.businessHours());

        validateSeatComposition(
                spaceInfo.seatCount(),
                spaceInfo.seatComposition()
        );

        normalizeVisitPurposes(spaceInfo.visitPurposes());
    }

    /**
     * 요일별 영업시간 검증.
     *
     * 허용 형식:
     * - HH:mm-HH:mm
     * - CLOSED
     *
     * 종료 시간이 시작 시간보다 이르면
     * 익일 종료로 처리할 수 있도록 허용한다.
     */
    public void validateBusinessHours(
            Map<String, String> businessHours
    ) {
        if (businessHours == null || businessHours.isEmpty()) {
            return;
        }

        for (Map.Entry<String, String> entry
                : businessHours.entrySet()) {

            String weekday = entry.getKey();
            String hours = entry.getValue();

            if (weekday == null
                    || !ALLOWED_WEEKDAYS.contains(weekday)) {
                throw invalid(
                        "올바르지 않은 영업 요일입니다: " + weekday
                );
            }

            if (hours == null || hours.isBlank()) {
                throw invalid(
                        "영업시간을 입력하거나 해당 요일을 제외해 주세요: "
                                + weekday
                );
            }

            if ("CLOSED".equals(hours)) {
                continue;
            }

            if (!BUSINESS_HOURS_PATTERN.matcher(hours).matches()) {
                throw invalid(
                        "영업시간 형식이 올바르지 않습니다: " + weekday
                );
            }

            String openTime = hours.substring(0, 5);
            String closeTime = hours.substring(6, 11);

            if (openTime.equals(closeTime)) {
                throw invalid(
                        "영업 시작 시간과 종료 시간은 같을 수 없습니다: "
                                + weekday
                );
            }
        }
    }

    /**
     * 전체 좌석 수 및 좌석 유형별 구성 검증.
     *
     * 일부 좌석 유형만 입력한 경우:
     * 구성 합계가 전체 좌석 수를 초과할 수 없다.
     *
     * 모든 좌석 유형을 입력한 경우:
     * 구성 합계와 전체 좌석 수가 일치해야 한다.
     */
    public void validateSeatComposition(
            Integer seatCount,
            SeatComposition composition
    ) {
        validateNonNegative(seatCount, "전체 좌석 수");

        if (composition == null) {
            return;
        }

        Integer single = composition.singleSeatCount();
        Integer doubleSeat = composition.doubleSeatCount();
        Integer four = composition.fourSeatCount();
        Integer group = composition.groupSeatCount();

        validateNonNegative(single, "1인석 수");
        validateNonNegative(doubleSeat, "2인석 수");
        validateNonNegative(four, "4인석 수");
        validateNonNegative(group, "단체석 수");

        long total = valueOrZero(single)
                + valueOrZero(doubleSeat)
                + valueOrZero(four)
                + valueOrZero(group);

        if (total > Integer.MAX_VALUE) {
            throw invalid(
                    "좌석 구성 합계가 허용 범위를 초과했습니다."
            );
        }

        boolean allProvided = single != null
                && doubleSeat != null
                && four != null
                && group != null;

        if (seatCount == null) {
            return;
        }

        if (total > seatCount) {
            throw invalid(
                    "좌석 구성 합계가 전체 좌석 수를 초과할 수 없습니다."
            );
        }

        if (allProvided && total != seatCount.longValue()) {
            throw invalid(
                    "전체 좌석 수와 좌석 구성 합계가 일치하지 않습니다."
            );
        }
    }

    /**
     * 방문 목적 중복 제거 및 null 요소 검증.
     * 최초 입력 순서를 유지한다.
     */
    public List<CafeVisitPurpose> normalizeVisitPurposes(
            List<CafeVisitPurpose> visitPurposes
    ) {
        if (visitPurposes == null) {
            return null;
        }

        Set<CafeVisitPurpose> uniquePurposes =
                new LinkedHashSet<>();

        for (CafeVisitPurpose purpose : visitPurposes) {
            if (purpose == null) {
                throw invalid(
                        "방문 목적에 올바르지 않은 값이 포함되어 있습니다."
                );
            }

            uniquePurposes.add(purpose);
        }

        return new ArrayList<>(uniquePurposes);
    }

    private void validateNonNegative(
            Integer value,
            String fieldName
    ) {
        if (value != null && value < 0) {
            throw invalid(fieldName + "는 0 이상이어야 합니다.");
        }
    }

    private long valueOrZero(Integer value) {
        return value == null ? 0L : value.longValue();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private BusinessException invalid(String message) {
        return new BusinessException(
                ErrorCode.INVALID_INPUT_VALUE,
                message
        );
    }
}
