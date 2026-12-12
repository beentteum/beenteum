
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
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * 기존 카페 정보와 PATCH 수정 요청을 병합한다.
 *
 * 미전송 필드는 기존 값을 유지하고,
 * 명시적인 null은 해당 정보의 제거로 처리한다.
 */
@Component
public class AdminCafePatchMerger {

    private final AdminCafePatchValidator patchValidator;
    private final AdminCafeValidator cafeValidator;
    private final Validator beanValidator;

    public AdminCafePatchMerger(
            AdminCafePatchValidator patchValidator,
            AdminCafeValidator cafeValidator,
            Validator beanValidator
    ) {
        this.patchValidator = patchValidator;
        this.cafeValidator = cafeValidator;
        this.beanValidator = beanValidator;
    }

    /**
     * 기존 정보와 수정 요청을 병합하고
     * 최종 데이터의 유효성을 검증한다.
     */
    public AdminCafeCreateRequest merge(
            AdminCafeCreateRequest current,
            AdminCafeUpdateRequest patch
    ) {
        if (current == null) {
            throw new BusinessException(
                    ErrorCode.RESOURCE_NOT_FOUND
            );
        }

        patchValidator.validate(patch);

        JsonNode body = patch.body();

        AdminCafeCreateRequest merged =
                new AdminCafeCreateRequest(

                        mergeValue(
                                body,
                                "name",
                                current.name(),
                                JsonNode::stringValue
                        ),

                        mergeValue(
                                body,
                                "phoneNumber",
                                current.phoneNumber(),
                                JsonNode::stringValue
                        ),

                        mergeValue(
                                body,
                                "address",
                                current.address(),
                                JsonNode::stringValue
                        ),

                        mergeValue(
                                body,
                                "roadAddress",
                                current.roadAddress(),
                                JsonNode::stringValue
                        ),

                        mergeValue(
                                body,
                                "detailAddress",
                                current.detailAddress(),
                                JsonNode::stringValue
                        ),

                        mergeLocation(
                                current.location(),
                                body.get("location")
                        ),

                        mergeSpaceInfo(
                                current.spaceInfo(),
                                body.get("spaceInfo")
                        )
                );

        validateMergedRequest(merged);

        return merged;
    }

    /**
     * 위치 좌표 병합.
     */
    private Location mergeLocation(
            Location current,
            JsonNode patch
    ) {
        if (patch == null) {
            return current;
        }

        Double currentLat = current == null
                ? null : current.lat();

        Double currentLng = current == null
                ? null : current.lng();

        return new Location(
                mergeValue(
                        patch,
                        "lat",
                        currentLat,
                        JsonNode::doubleValue
                ),
                mergeValue(
                        patch,
                        "lng",
                        currentLng,
                        JsonNode::doubleValue
                )
        );
    }

    /**
     * 카페 공간 정보 병합.
     */
    private SpaceInfo mergeSpaceInfo(
            SpaceInfo current,
            JsonNode patch
    ) {
        if (patch == null) {
            return current;
        }

        SpaceInfo base = current == null
                ? emptySpaceInfo()
                : current;

        return new SpaceInfo(

                mergeBusinessHours(
                        base.businessHours(),
                        patch.get("businessHours")
                ),

                mergeValue(
                        patch,
                        "seatType",
                        base.seatType(),
                        JsonNode::stringValue
                ),

                mergeValue(
                        patch,
                        "seatCount",
                        base.seatCount(),
                        JsonNode::intValue
                ),

                mergeSeatComposition(
                        base.seatComposition(),
                        patch.get("seatComposition")
                ),

                mergeValue(
                        patch,
                        "outletType",
                        base.outletType(),
                        node -> CafeOutletType.valueOf(
                                node.stringValue()
                        )
                ),

                mergeValue(
                        patch,
                        "wifiType",
                        base.wifiType(),
                        node -> CafeWifiType.valueOf(
                                node.stringValue()
                        )
                ),

                mergeValue(
                        patch,
                        "noiseLevel",
                        base.noiseLevel(),
                        node -> CafeNoiseLevel.valueOf(
                                node.stringValue()
                        )
                ),

                mergeVisitPurposes(
                        base.visitPurposes(),
                        patch.get("visitPurposes")
                )
        );
    }

    /**
     * 요일별 영업시간 병합.
     *
     * 미전송된 요일은 유지하고,
     * null로 전송된 요일은 제거한다.
     */
    private Map<String, String> mergeBusinessHours(
            Map<String, String> current,
            JsonNode patch
    ) {
        if (patch == null) {
            return current;
        }

        if (patch.isNull()) {
            return null;
        }

        Map<String, String> merged =
                new LinkedHashMap<>();

        if (current != null) {
            merged.putAll(current);
        }

        for (String weekday : patch.propertyNames()) {
            JsonNode value = patch.get(weekday);

            if (value.isNull()) {
                merged.remove(weekday);
            } else {
                merged.put(
                        weekday,
                        value.stringValue()
                );
            }
        }

        return merged.isEmpty() ? null : merged;
    }

    /**
     * 좌석 유형별 구성 정보 병합.
     */
    private SeatComposition mergeSeatComposition(
            SeatComposition current,
            JsonNode patch
    ) {
        if (patch == null) {
            return current;
        }

        if (patch.isNull()) {
            return null;
        }

        SeatComposition base = current == null
                ? new SeatComposition(null, null, null, null)
                : current;

        return new SeatComposition(

                mergeValue(
                        patch,
                        "singleSeatCount",
                        base.singleSeatCount(),
                        JsonNode::intValue
                ),

                mergeValue(
                        patch,
                        "doubleSeatCount",
                        base.doubleSeatCount(),
                        JsonNode::intValue
                ),

                mergeValue(
                        patch,
                        "fourSeatCount",
                        base.fourSeatCount(),
                        JsonNode::intValue
                ),

                mergeValue(
                        patch,
                        "groupSeatCount",
                        base.groupSeatCount(),
                        JsonNode::intValue
                )
        );
    }

    /**
     * 방문 목적 배열 병합.
     *
     * 배열을 전달하면 기존 배열 전체를 교체한다.
     */
    private List<CafeVisitPurpose> mergeVisitPurposes(
            List<CafeVisitPurpose> current,
            JsonNode patch
    ) {
        if (patch == null) {
            return current;
        }

        if (patch.isNull()) {
            return null;
        }

        List<CafeVisitPurpose> purposes =
                new ArrayList<>();

        for (JsonNode node : patch) {
            purposes.add(
                    CafeVisitPurpose.valueOf(
                            node.stringValue()
                    )
            );
        }

        return cafeValidator.normalizeVisitPurposes(
                purposes
        );
    }

    /**
     * 일반 필드 병합.
     *
     * 미전송: 기존 값 유지
     * null: 기존 값 제거
     * 정상값: 새로운 값으로 변경
     */
    private <T> T mergeValue(
            JsonNode parent,
            String field,
            T currentValue,
            Function<JsonNode, T> converter
    ) {
        JsonNode value = parent.get(field);

        if (value == null) {
            return currentValue;
        }

        if (value.isNull()) {
            return null;
        }

        return converter.apply(value);
    }

    /**
     * 공간 정보가 없는 기존 카페의 병합 기준값.
     */
    private SpaceInfo emptySpaceInfo() {
        return new SpaceInfo(
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

    /**
     * 병합된 전체 데이터에 대해
     * Jakarta Validation 및 복합 검증을 수행한다.
     */
    private void validateMergedRequest(
            AdminCafeCreateRequest request
    ) {
        var violations = beanValidator.validate(request);

        if (!violations.isEmpty()) {
            var violation = violations.iterator().next();

            throw new BusinessException(
                    ErrorCode.INVALID_INPUT_VALUE,
                    violation.getPropertyPath()
                            + ": "
                            + violation.getMessage()
            );
        }

        cafeValidator.validateCreate(request);
    }
}
