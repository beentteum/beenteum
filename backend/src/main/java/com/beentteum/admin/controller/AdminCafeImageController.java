
package com.beentteum.admin.controller;

import com.beentteum.admin.dto.AdminCafeImageResponse;
import com.beentteum.admin.model.CafeImageType;
import com.beentteum.admin.service.AdminCafeImageService;
import com.beentteum.common.response.ApiResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 관리자 카페 이미지 관리 REST API.
 */
@RestController
@RequestMapping("/api/admin/cafes/{cafeId}/images")
public class AdminCafeImageController {

    private final AdminCafeImageService imageService;

    public AdminCafeImageController(
            AdminCafeImageService imageService
    ) {
        this.imageService = imageService;
    }

    // ==================================================
    // 이미지 신규 등록
    // ==================================================

    @PostMapping(
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<ApiResponse<AdminCafeImageResponse>>
            uploadImage(
                    @AuthenticationPrincipal String userId,
                    @PathVariable("cafeId") long cafeId,
                    @RequestParam("file") MultipartFile file,
                    @RequestParam("imageType") CafeImageType imageType,
                    @RequestParam("sortOrder") Integer sortOrder
            ) {

        AdminCafeImageResponse response =
                imageService.uploadImage(
                        userId,
                        cafeId,
                        file,
                        imageType,
                        sortOrder
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    // ==================================================
    // 기존 이미지 교체
    // ==================================================

    @PutMapping(
            value = "/{imageId}",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<ApiResponse<AdminCafeImageResponse>>
            replaceImage(
                    @AuthenticationPrincipal String userId,
                    @PathVariable("cafeId") long cafeId,
                    @PathVariable("imageId") long imageId,
                    @RequestParam("file") MultipartFile file
            ) {

        AdminCafeImageResponse response =
                imageService.replaceImage(
                        userId,
                        cafeId,
                        imageId,
                        file
                );

        return ResponseEntity.ok(
                ApiResponse.success(response)
        );
    }

    // ==================================================
    // 개별 이미지 삭제
    // ==================================================

    @DeleteMapping("/{imageId}")
    public ResponseEntity<ApiResponse<Void>>
            deleteImage(
                    @AuthenticationPrincipal String userId,
                    @PathVariable("cafeId") long cafeId,
                    @PathVariable("imageId") long imageId
            ) {

        imageService.deleteImage(
                userId,
                cafeId,
                imageId
        );

        return ResponseEntity.ok(
                ApiResponse.<Void>success(
                        "요청이 성공적으로 처리되었습니다.",
                        null
                )
        );
    }
}
