
package com.beentteum.admin.dto;

import com.beentteum.admin.model.CafeImageType;
import java.time.Instant;

/**
 * 관리자 카페 이미지 등록 및 교체 응답 DTO.
 */
public record AdminCafeImageResponse(
        String imageId,
        String cafeId,
        String imageUrl,
        CafeImageType imageType,
        String originalFilename,
        int sortOrder,
        Instant createdAt
) {
}
