
package com.beentteum.admin.dto;

import com.beentteum.admin.model.CafeNoiseLevel;
import com.beentteum.admin.model.CafeOutletType;
import com.beentteum.admin.model.CafeVisitPurpose;
import com.beentteum.admin.model.CafeWifiType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/**
 * 관리자 카페 신규 등록 요청.
 */
public record AdminCafeCreateRequest(

        @NotBlank(message = "카페명은 필수입니다.")
        @Size(max = 200, message = "카페명은 200자 이하여야 합니다.")
        String name,

        @Pattern(
                regexp = "^(?:\\+82[- ]?)?0?\\d{1,3}[- ]?\\d{3,4}[- ]?\\d{4}$",
                message = "전화번호 형식이 올바르지 않습니다."
        )
        String phoneNumber,

        String address,

        String roadAddress,

        String detailAddress,

        @NotNull(message = "카페 위치 정보는 필수입니다.")
        @Valid
        Location location,

        @Valid
        SpaceInfo spaceInfo
) {

    public AdminCafeCreateRequest {
        name = normalize(name);
        phoneNumber = normalize(phoneNumber);
        address = normalize(address);
        roadAddress = normalize(roadAddress);
        detailAddress = normalize(detailAddress);
    }

    /**
     * 카페 위치 좌표.
     */
    public record Location(

            @NotNull(message = "위도는 필수입니다.")
            @DecimalMin(
                    value = "-90.0",
                    message = "위도 범위가 올바르지 않습니다."
            )
            @DecimalMax(
                    value = "90.0",
                    message = "위도 범위가 올바르지 않습니다."
            )
            Double lat,

            @NotNull(message = "경도는 필수입니다.")
            @DecimalMin(
                    value = "-180.0",
                    message = "경도 범위가 올바르지 않습니다."
            )
            @DecimalMax(
                    value = "180.0",
                    message = "경도 범위가 올바르지 않습니다."
            )
            Double lng
    ) {
    }

    /**
     * 카페 공간 정보.
     */
    public record SpaceInfo(

            Map<String, String> businessHours,

            @Size(max = 100, message = "좌석 유형은 100자 이하여야 합니다.")
            String seatType,

            @Min(value = 0, message = "전체 좌석 수는 0 이상이어야 합니다.")
            Integer seatCount,

            @Valid
            SeatComposition seatComposition,

            CafeOutletType outletType,

            CafeWifiType wifiType,

            CafeNoiseLevel noiseLevel,

            List<@NotNull CafeVisitPurpose> visitPurposes
    ) {

        public SpaceInfo {
            seatType = normalize(seatType);
        }
    }

    /**
     * 좌석 유형별 좌석 수.
     */
    public record SeatComposition(

            @Min(value = 0, message = "1인석 수는 0 이상이어야 합니다.")
            Integer singleSeatCount,

            @Min(value = 0, message = "2인석 수는 0 이상이어야 합니다.")
            Integer doubleSeatCount,

            @Min(value = 0, message = "4인석 수는 0 이상이어야 합니다.")
            Integer fourSeatCount,

            @Min(value = 0, message = "단체석 수는 0 이상이어야 합니다.")
            Integer groupSeatCount
    ) {
    }

    /**
     * 문자열 앞뒤 공백 제거.
     * 빈 문자열과 공백만 있는 값은 null로 변환한다.
     */
    private static String normalize(String value) {
        if (value == null) {
            return null;
        }

        String stripped = value.strip();
        return stripped.isEmpty() ? null : stripped;
    }
}
