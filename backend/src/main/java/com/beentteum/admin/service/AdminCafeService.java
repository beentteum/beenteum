package com.beentteum.admin.service;

import com.beentteum.admin.dto.AdminCafeCreateRequest;
import com.beentteum.admin.dto.AdminCafeCreateRequest.Location;
import com.beentteum.admin.dto.AdminCafeCreateRequest.SpaceInfo;
import com.beentteum.admin.dto.AdminCafeCreateRequest.SeatComposition;
import com.beentteum.admin.dto.AdminCafeDetailResponse;
import com.beentteum.admin.dto.AdminCafeListQuery;
import com.beentteum.admin.dto.AdminCafeListResponse;
import com.beentteum.admin.dto.AdminCafeSaveResponse;
import com.beentteum.admin.dto.AdminCafeSummaryResponse;
import com.beentteum.admin.dto.AdminCafeUpdateRequest;
import com.beentteum.admin.repository.AdminCafeRepository;
import com.beentteum.admin.repository.AdminCafeAuditRepository;
import com.beentteum.audit.AuditAction;
import com.beentteum.admin.validation.AdminCafeAccessValidator;
import com.beentteum.admin.validation.AdminCafeCreateValidator;
import com.beentteum.admin.validation.AdminCafeWriteAccessValidator;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

/** 관리자 카페 관리 기능의 비즈니스 로직을 담당한다. */
@Service
public class AdminCafeService {

    private final AdminCafeRepository adminCafeRepository;
    private final AdminCafeAccessValidator accessValidator;
    private final AdminCafeCreateValidator createValidator;
    private final AdminCafePatchMerger patchMerger;
    private final AdminCafeWriteAccessValidator writeAccessValidator;
    private final AdminCafeAuditRepository auditRepository;

    public AdminCafeService(
            AdminCafeRepository adminCafeRepository,
            AdminCafeAccessValidator accessValidator,
            AdminCafeCreateValidator createValidator,
            AdminCafePatchMerger patchMerger,
            AdminCafeWriteAccessValidator writeAccessValidator,
            AdminCafeAuditRepository auditRepository
    ) {
        this.adminCafeRepository = adminCafeRepository;
        this.accessValidator = accessValidator;
        this.createValidator = createValidator;
        this.patchMerger = patchMerger;
        this.writeAccessValidator = writeAccessValidator;
        this.auditRepository = auditRepository;
    }

    @Transactional(readOnly = true)
    public AdminCafeSummaryResponse getSummary(String userId) {
        accessValidator.validateAdmin(userId);
        return adminCafeRepository.findSummary();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminCafeListResponse getCafes(String userId, AdminCafeListQuery query) {
        accessValidator.validateAdmin(userId);
        validateListQuery(query);

        long totalElements = adminCafeRepository.countAll(query);
        List<AdminCafeListResponse.Item> items = adminCafeRepository.findAll(query);
        long totalPages = totalElements / query.size();
        if (totalElements % query.size() != 0) {
            totalPages++;
        }
        return new AdminCafeListResponse(
                items, query.page(), query.size(), totalElements, totalPages,
                (long) query.page() + 1 < totalPages
        );
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminCafeDetailResponse getCafeDetail(String userId, long cafeId) {
        accessValidator.validateAdmin(userId);
        validateCafeId(cafeId);
        return findExistingCafe(cafeId);
    }

    /** 신규 카페 등록: 관리자 행 잠금 후 기본 정보와 공간 정보를 저장한다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminCafeSaveResponse createCafe(String userId, JsonNode body) {
        long adminId = writeAccessValidator.validateAndLockAdmin(userId);
        AdminCafeCreateRequest request = createValidator.validateAndConvert(body);
        long cafeId = adminCafeRepository.insertCafe(request);
        if (request.spaceInfo() != null) {
            adminCafeRepository.insertSpaceInfo(cafeId, request.spaceInfo(), adminId);
        }
        auditRepository.insertLog(adminId, cafeId, AuditAction.CREATE, null,
                auditRepository.snapshot(cafeId));
        return new AdminCafeSaveResponse(Long.toString(cafeId));
    }

    /** 회원 행 -> 카페 행 순서로 잠근 뒤 PATCH 요청을 병합하고 저장한다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminCafeSaveResponse updateCafe(String userId, long cafeId, JsonNode body) {
        long adminId = writeAccessValidator.validateAndLockAdmin(userId);
        validateCafeId(cafeId);
        AdminCafeUpdateRequest patch = new AdminCafeUpdateRequest(body);
        lockExistingCafe(cafeId);

        String before = auditRepository.snapshot(cafeId);
        AdminCafeDetailResponse currentDetail = findExistingCafe(cafeId);
        AdminCafeCreateRequest merged = patchMerger.merge(toCreateRequest(currentDetail), patch);

        if (adminCafeRepository.updateCafe(cafeId, merged) != 1) {
            throw cafeNotFound();
        }

        JsonNode spacePatch = patch.body().get("spaceInfo");
        if (spacePatch != null && spacePatch.isObject() && !spacePatch.isEmpty()) {
            adminCafeRepository.upsertSpaceInfo(
                    cafeId, merged.spaceInfo(), adminId,
                    spacePatch.has("outletType"), spacePatch.has("wifiType")
            );
        }
        auditRepository.insertLog(adminId, cafeId, AuditAction.UPDATE, before,
                auditRepository.snapshot(cafeId));
        return new AdminCafeSaveResponse(Long.toString(cafeId));
    }

    /** 카페를 비활성화한다. 연관 데이터는 삭제하지 않는다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deleteCafe(String userId, long cafeId) {
        long adminId = writeAccessValidator.validateAndLockAdmin(userId);
        validateCafeId(cafeId);
        lockExistingCafe(cafeId);
        String before = auditRepository.snapshot(cafeId);
        if (adminCafeRepository.softDeleteCafe(cafeId) != 1) {
            throw cafeNotFound();
        }
        auditRepository.insertLog(adminId, cafeId, AuditAction.DEACTIVATE, before,
                auditRepository.snapshot(cafeId));
    }

    private void lockExistingCafe(long cafeId) {
        if (!adminCafeRepository.lockCafe(cafeId)) {
            throw cafeNotFound();
        }
    }

    private AdminCafeDetailResponse findExistingCafe(long cafeId) {
        return adminCafeRepository.findById(cafeId).orElseThrow(this::cafeNotFound);
    }

    private BusinessException cafeNotFound() {
        return new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "카페를 찾을 수 없습니다.");
    }

    private AdminCafeCreateRequest toCreateRequest(AdminCafeDetailResponse detail) {
        return new AdminCafeCreateRequest(
                detail.name(), detail.phoneNumber(), detail.address(), detail.roadAddress(),
                detail.detailAddress(), toLocation(detail.location()), toSpaceInfo(detail.spaceInfo())
        );
    }

    private Location toLocation(AdminCafeDetailResponse.Location location) {
        return location == null ? null : new Location(location.lat(), location.lng());
    }

    private SpaceInfo toSpaceInfo(AdminCafeDetailResponse.SpaceInfo spaceInfo) {
        if (spaceInfo == null) {
            return null;
        }
        return new SpaceInfo(
                toBusinessHours(spaceInfo.businessHours()), spaceInfo.seatType(), spaceInfo.seatCount(),
                toSeatComposition(spaceInfo.seatComposition()), spaceInfo.outletType(),
                spaceInfo.wifiType(), spaceInfo.noiseLevel(), spaceInfo.visitPurposes()
        );
    }

    private SeatComposition toSeatComposition(AdminCafeDetailResponse.SeatComposition seats) {
        return seats == null ? null : new SeatComposition(
                seats.singleSeatCount(), seats.doubleSeatCount(), seats.fourSeatCount(), seats.groupSeatCount()
        );
    }

    private Map<String, String> toBusinessHours(JsonNode businessHours) {
        if (businessHours == null || businessHours.isNull()) {
            return null;
        }
        if (!businessHours.isObject()) {
            throw invalidExistingHours();
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (String weekday : businessHours.propertyNames()) {
            JsonNode value = businessHours.get(weekday);
            if (value == null || !value.isString()) {
                throw invalidExistingHours();
            }
            result.put(weekday, value.stringValue());
        }
        return result;
    }

    private BusinessException invalidExistingHours() {
        return new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR, "기존 영업시간 데이터 형식이 올바르지 않습니다.");
    }

    private void validateCafeId(long cafeId) {
        if (cafeId <= 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "유효하지 않은 카페 ID입니다.");
        }
    }

    private void validateListQuery(AdminCafeListQuery query) {
        if (query == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "목록 조회 조건이 필요합니다.");
        }
        if (query.page() < 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "페이지 번호는 0 이상이어야 합니다.");
        }
        if (query.size() < 1 || query.size() > 100) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "조회 개수는 1 이상 100 이하여야 합니다.");
        }
        if (query.q().length() > 200) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "검색어는 200자 이하여야 합니다.");
        }
        if (query.region().length() > 100) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "지역명은 100자 이하여야 합니다.");
        }
    }
}
