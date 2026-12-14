
package com.beentteum.admin.validation;

import com.beentteum.admin.dto.AdminCafeCreateRequest;
import com.beentteum.admin.dto.AdminCafeUpdateRequest;
import com.beentteum.admin.model.CafeVisitPurpose;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import jakarta.validation.Validator;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 관리자 카페 신규 등록 요청 검증 및 DTO 변환.
 *
 * JSON 자료형 검증을 먼저 수행하여
 * 잘못된 입력값의 자동 형 변환을 방지한다.
 */
@Component
public class AdminCafeCreateValidator {

    private final AdminCafePatchValidator patchValidator;
    private final AdminCafeValidator cafeValidator;
    private final Validator beanValidator;
    private final JsonMapper jsonMapper;

    public AdminCafeCreateValidator(
            AdminCafePatchValidator patchValidator,
            AdminCafeValidator cafeValidator,
            Validator beanValidator,
            JsonMapper jsonMapper
    ) {
        this.patchValidator = patchValidator;
        this.cafeValidator = cafeValidator;
        this.beanValidator = beanValidator;
        this.jsonMapper = jsonMapper;
    }

    /**
     * 원본 JSON 검증 및 등록 DTO 변환.
     */
    public AdminCafeCreateRequest validateAndConvert(
            JsonNode body
    ) {
        if (body == null || !body.isObject()) {
            throw invalid("카페 등록 요청은 JSON 객체여야 합니다.");
        }

        if (body.isEmpty()) {
            throw invalid("카페 등록 정보를 입력해 주세요.");
        }

        validateJsonStructure(body);

        AdminCafeCreateRequest request =
                jsonMapper.treeToValue(
                        body,
                        AdminCafeCreateRequest.class
                );

        validateRequest(request);

        return normalizeRequest(request);
    }

    /**
     * 허용 필드 및 JSON 자료형 검증.
     *
     * PATCH와 공통된 필드 검증 로직을 재사용한다.
     * 신규 등록에서는 spaceInfo 전체의 null을 허용한다.
     */
    private void validateJsonStructure(JsonNode body) {
        ObjectNode validationBody =
                (ObjectNode) body.deepCopy();

        JsonNode spaceInfo =
                validationBody.get("spaceInfo");

        if (spaceInfo != null && spaceInfo.isNull()) {
            validationBody.remove("spaceInfo");
        }

        if (validationBody.isEmpty()) {
            throw invalid("카페 등록 정보를 입력해 주세요.");
        }

        patchValidator.validate(
                new AdminCafeUpdateRequest(validationBody)
        );
    }

    /**
     * DTO 필드 검증 및 복합 유효성 검증.
     */
    private void validateRequest(
            AdminCafeCreateRequest request
    ) {
        cafeValidator.validateCreate(request);

        var violations =
                beanValidator.validate(request);

        if (!violations.isEmpty()) {
            var violation =
                    violations.iterator().next();

            throw invalid(
                    violation.getPropertyPath()
                            + ": "
                            + violation.getMessage()
            );
        }
    }

    /**
     * 방문 목적 중복 제거 등 등록 데이터 정규화.
     */
    private AdminCafeCreateRequest normalizeRequest(
            AdminCafeCreateRequest request
    ) {
        var spaceInfo = request.spaceInfo();

        if (spaceInfo == null) {
            return request;
        }

        List<CafeVisitPurpose> purposes =
                cafeValidator.normalizeVisitPurposes(
                        spaceInfo.visitPurposes()
                );

        var normalizedSpaceInfo =
                new AdminCafeCreateRequest.SpaceInfo(
                        spaceInfo.businessHours(),
                        spaceInfo.seatType(),
                        spaceInfo.seatCount(),
                        spaceInfo.seatComposition(),
                        spaceInfo.outletType(),
                        spaceInfo.wifiType(),
                        spaceInfo.noiseLevel(),
                        purposes
                );

        return new AdminCafeCreateRequest(
                request.name(),
                request.phoneNumber(),
                request.address(),
                request.roadAddress(),
                request.detailAddress(),
                request.location(),
                normalizedSpaceInfo
        );
    }

    private BusinessException invalid(String message) {
        return new BusinessException(
                ErrorCode.INVALID_INPUT_VALUE,
                message
        );
    }
}
