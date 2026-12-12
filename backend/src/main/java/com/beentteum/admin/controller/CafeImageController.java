
package com.beentteum.admin.controller;

import com.beentteum.admin.config.CafeImageStorageProperties;
import com.beentteum.admin.repository.AdminCafeImageRepository;
import com.beentteum.admin.storage.LocalCafeImageStorage;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;

import java.util.regex.Pattern;

import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 활성 카페에 등록된 이미지 파일 조회 API.
 */
@RestController
@RequestMapping("${app.cafe-image.url-prefix:/uploads/cafes}")
public class CafeImageController {

    private static final Pattern FILENAME_PATTERN =
            Pattern.compile(
                    "^[0-9a-f]{8}-[0-9a-f]{4}-"
                    + "[0-9a-f]{4}-[0-9a-f]{4}-"
                    + "[0-9a-f]{12}\\.(jpg|png|webp)$"
            );

    private final AdminCafeImageRepository imageRepository;
    private final LocalCafeImageStorage imageStorage;
    private final String urlPrefix;

    public CafeImageController(
            AdminCafeImageRepository imageRepository,
            LocalCafeImageStorage imageStorage,
            CafeImageStorageProperties properties
    ) {
        this.imageRepository = imageRepository;
        this.imageStorage = imageStorage;
        this.urlPrefix = properties.getUrlPrefix()
                .strip()
                .replaceAll("/+$", "");
    }

    @GetMapping("/{cafeId}/{filename}")
    public ResponseEntity<Resource> getImage(
            @PathVariable("cafeId") long cafeId,
            @PathVariable("filename") String filename
    ) {
        if (cafeId <= 0
                || !FILENAME_PATTERN.matcher(filename).matches()) {
            throw imageNotFound();
        }

        String imageUrl =
                urlPrefix + "/" + cafeId + "/" + filename;

        if (!imageRepository.existsActiveImage(
                cafeId,
                imageUrl
        )) {
            throw imageNotFound();
        }

        Resource resource =
                imageStorage.load(imageUrl);

        return ResponseEntity.ok()
                .contentType(resolveContentType(filename))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(resource);
    }

    private MediaType resolveContentType(String filename) {

        if (filename.endsWith(".jpg")) {
            return MediaType.IMAGE_JPEG;
        }

        if (filename.endsWith(".png")) {
            return MediaType.IMAGE_PNG;
        }

        if (filename.endsWith(".webp")) {
            return MediaType.parseMediaType("image/webp");
        }

        throw imageNotFound();
    }

    private BusinessException imageNotFound() {

        return new BusinessException(
                ErrorCode.RESOURCE_NOT_FOUND,
                "카페 이미지를 찾을 수 없습니다."
        );
    }
}
