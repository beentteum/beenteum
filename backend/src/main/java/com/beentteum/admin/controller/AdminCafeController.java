
package com.beentteum.admin.controller;

import com.beentteum.admin.dto.AdminCafeDetailResponse;
import com.beentteum.admin.dto.AdminCafeListQuery;
import com.beentteum.admin.dto.AdminCafeListResponse;
import com.beentteum.admin.dto.AdminCafeSaveResponse;
import com.beentteum.admin.dto.AdminCafeSummaryResponse;
import com.beentteum.admin.service.AdminCafeService;
import com.beentteum.common.response.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 관리자 카페 관리 REST API.
 *
 * 요청 및 응답 처리를 담당하며,
 * 권한 검증과 비즈니스 로직은 Service에 위임한다.
 */
@RestController
@RequestMapping("/api/admin/cafes")
public class AdminCafeController {

    private final AdminCafeService adminCafeService;

    public AdminCafeController(
            AdminCafeService adminCafeService
    ) {
        this.adminCafeService = adminCafeService;
    }

    // ==================================================
    // 카페 현황 집계
    // ==================================================

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<AdminCafeSummaryResponse>>
            getSummary(
                    @AuthenticationPrincipal String userId
            ) {

        AdminCafeSummaryResponse response =
                adminCafeService.getSummary(userId);

        return ResponseEntity.ok(
                ApiResponse.success(response)
        );
    }

    // ==================================================
    // 관리자 카페 목록 조회
    // ==================================================

    @GetMapping
    public ResponseEntity<ApiResponse<AdminCafeListResponse>>
            getCafes(
                    @AuthenticationPrincipal String userId,
                    @Valid @ModelAttribute AdminCafeListQuery query
            ) {

        AdminCafeListResponse response =
                adminCafeService.getCafes(
                        userId,
                        query
                );

        return ResponseEntity.ok(
                ApiResponse.success(response)
        );
    }

    // ==================================================
    // 관리자 카페 상세 조회
    // ==================================================

    @GetMapping("/{cafeId}")
    public ResponseEntity<ApiResponse<AdminCafeDetailResponse>>
            getCafeDetail(
                    @AuthenticationPrincipal String userId,
                    @PathVariable("cafeId") long cafeId
            ) {

        AdminCafeDetailResponse response =
                adminCafeService.getCafeDetail(
                        userId,
                        cafeId
                );

        return ResponseEntity.ok(
                ApiResponse.success(response)
        );
    }

    // ==================================================
    // 신규 카페 등록
    // ==================================================

    @PostMapping
    public ResponseEntity<ApiResponse<AdminCafeSaveResponse>>
            createCafe(
                    @AuthenticationPrincipal String userId,
                    @RequestBody JsonNode body
            ) {

        AdminCafeSaveResponse response =
                adminCafeService.createCafe(
                        userId,
                        body
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    // ==================================================
    // 카페 정보 수정
    // ==================================================

    @PatchMapping("/{cafeId}")
    public ResponseEntity<ApiResponse<AdminCafeSaveResponse>>
            updateCafe(
                    @AuthenticationPrincipal String userId,
                    @PathVariable("cafeId") long cafeId,
                    @RequestBody JsonNode body
            ) {

        AdminCafeSaveResponse response =
                adminCafeService.updateCafe(
                        userId,
                        cafeId,
                        body
                );

        return ResponseEntity.ok(
                ApiResponse.success(response)
        );
    }

    // ==================================================
    // 카페 논리 삭제
    // ==================================================


@DeleteMapping("/{cafeId}")
public ResponseEntity<ApiResponse<Void>> deleteCafe(
        @AuthenticationPrincipal String userId,
        @PathVariable("cafeId") long cafeId
) {
    adminCafeService.deleteCafe(userId, cafeId);

    return ResponseEntity.ok(
            ApiResponse.<Void>success(
                    "요청이 성공적으로 처리되었습니다.",
                    null
            )
    );
}
}
