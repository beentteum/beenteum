
package com.beentteum.admin.validation;

import com.beentteum.admin.model.CafeImageType;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

/**
 * 관리자 카페 이미지 업로드 요청 검증.
 */
@Component
public class AdminCafeImageValidator {

    private static final int MAX_FILENAME_LENGTH = 255;

    private static final Map<String, String> ALLOWED_TYPES =
            Map.of(
                    "jpg", "image/jpeg",
                    "jpeg", "image/jpeg",
                    "png", "image/png",
                    "webp", "image/webp"
            );

    private final long maxFileSize;

    public AdminCafeImageValidator(
            @Value("${spring.servlet.multipart.max-file-size:5MB}")
            DataSize maxFileSize
    ) {
        this.maxFileSize = maxFileSize.toBytes();

        if (this.maxFileSize <= 0) {
            throw new IllegalArgumentException(
                    "이미지 최대 파일 크기는 0보다 커야 합니다."
            );
        }
    }

    /**
     * 신규 이미지 등록 요청 검증.
     */
    public ValidatedImage validateUpload(
            MultipartFile file,
            CafeImageType imageType,
            Integer sortOrder
    ) {
        validateImagePosition(imageType, sortOrder);

        return validateFile(file);
    }

    /**
     * 이미지 교체 요청 검증.
     */
    public ValidatedImage validateReplacement(
            MultipartFile file
    ) {
        return validateFile(file);
    }

    /**
     * 이미지 유형 및 표시 순서 검증.
     */
    public void validateImagePosition(
            CafeImageType imageType,
            Integer sortOrder
    ) {
        if (imageType == null) {
            throw invalid("이미지 유형은 필수입니다.");
        }

        if (sortOrder == null) {
            throw invalid("이미지 표시 순서는 필수입니다.");
        }

        if (!imageType.isValidSortOrder(sortOrder)) {
            throw invalid(
                    "이미지 유형에 맞지 않는 표시 순서입니다."
            );
        }
    }

    /**
     * 이미지 파일 검증.
     */
    private ValidatedImage validateFile(
            MultipartFile file
    ) {
        if (file == null || file.isEmpty()) {
            throw invalid("이미지 파일은 필수입니다.");
        }

        if (file.getSize() > maxFileSize) {
            throw invalid(
                    "이미지 파일의 최대 허용 크기를 초과했습니다."
            );
        }

        String originalFilename =
                validateFilename(file.getOriginalFilename());

        String extension =
                extractExtension(originalFilename);

        String expectedMimeType =
                ALLOWED_TYPES.get(extension);

        if (expectedMimeType == null) {
            throw invalid(
                    "JPG, JPEG, PNG, WEBP 형식만 허용됩니다."
            );
        }

        String contentType = file.getContentType();

        if (contentType == null
                || !expectedMimeType.equalsIgnoreCase(
                        contentType.strip()
                )) {

            throw invalid(
                    "이미지 확장자와 MIME Type이 일치하지 않습니다."
            );
        }

        validateSignature(file, extension);

        String normalizedExtension =
                "jpeg".equals(extension)
                        ? "jpg"
                        : extension;

        return new ValidatedImage(
                originalFilename,
                normalizedExtension,
                expectedMimeType,
                file.getSize()
        );
    }

    /**
     * 원본 파일명 검증.
     */
    private String validateFilename(String filename) {

        if (filename == null || filename.isBlank()) {
            throw invalid("이미지 파일명이 필요합니다.");
        }

        String normalized = filename.strip();

        if (normalized.length() > MAX_FILENAME_LENGTH) {
            throw invalid("이미지 파일명이 너무 깁니다.");
        }

        if (normalized.contains("/")
                || normalized.contains("\\")
                || normalized.contains(":")
                || normalized.codePoints()
                        .anyMatch(Character::isISOControl)) {

            throw invalid(
                    "허용되지 않는 이미지 파일명입니다."
            );
        }

        return normalized;
    }

    /**
     * 파일 확장자 추출.
     */
    private String extractExtension(String filename) {

        int dotIndex = filename.lastIndexOf('.');

        if (dotIndex <= 0
                || dotIndex == filename.length() - 1) {

            throw invalid(
                    "이미지 파일 확장자가 필요합니다."
            );
        }

        return filename.substring(dotIndex + 1)
                .toLowerCase(Locale.ROOT);
    }

    /**
     * 이미지 파일의 실제 시그니처 검증.
     */
    private void validateSignature(
            MultipartFile file,
            String extension
    ) {
        byte[] header;

        try (InputStream inputStream =
                     file.getInputStream()) {

            header = inputStream.readNBytes(12);

        } catch (IOException exception) {
            throw invalid(
                    "이미지 파일을 읽을 수 없습니다."
            );
        }

        boolean valid = switch (extension) {

            case "jpg", "jpeg" ->
                    isJpeg(header);

            case "png" ->
                    isPng(header);

            case "webp" ->
                    isWebp(header);

            default -> false;
        };

        if (!valid) {
            throw invalid(
                    "이미지의 실제 파일 형식이 올바르지 않습니다."
            );
        }
    }

    private boolean isJpeg(byte[] header) {

        return matches(
                header,
                0,
                0xFF, 0xD8, 0xFF
        );
    }

    private boolean isPng(byte[] header) {

        return matches(
                header,
                0,
                0x89, 0x50, 0x4E, 0x47,
                0x0D, 0x0A, 0x1A, 0x0A
        );
    }

    private boolean isWebp(byte[] header) {

        return matches(
                header,
                0,
                0x52, 0x49, 0x46, 0x46
        ) && matches(
                header,
                8,
                0x57, 0x45, 0x42, 0x50
        );
    }

    private boolean matches(
            byte[] bytes,
            int offset,
            int... expected
    ) {
        if (bytes.length < offset + expected.length) {
            return false;
        }

        for (int i = 0; i < expected.length; i++) {

            if ((bytes[offset + i] & 0xFF)
                    != expected[i]) {

                return false;
            }
        }

        return true;
    }

    private BusinessException invalid(String message) {

        return new BusinessException(
                ErrorCode.INVALID_INPUT_VALUE,
                message
        );
    }

    /**
     * 검증을 완료한 이미지 메타데이터.
     */
    public record ValidatedImage(
            String originalFilename,
            String extension,
            String contentType,
            long size
    ) {
    }
}
