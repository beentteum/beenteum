
package com.beentteum.admin.storage;

import com.beentteum.admin.config.CafeImageStorageProperties;
import com.beentteum.admin.validation.AdminCafeImageValidator.ValidatedImage;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;

/**
 * 로컬 파일 시스템 기반 카페 이미지 저장소.
 */
@Component
public class LocalCafeImageStorage implements CafeImageStorage {

    private static final Logger log =
            LoggerFactory.getLogger(LocalCafeImageStorage.class);

    private static final Set<String> ALLOWED_EXTENSIONS =
            Set.of("jpg", "png", "webp");

    private static final Pattern STORED_FILENAME_PATTERN =
            Pattern.compile(
                    "^[0-9a-f]{8}-[0-9a-f]{4}-"
                    + "[0-9a-f]{4}-[0-9a-f]{4}-"
                    + "[0-9a-f]{12}\\.(jpg|png|webp)$"
            );

    private final Path uploadRoot;
    private final String urlPrefix;

    public LocalCafeImageStorage(
            CafeImageStorageProperties properties
    ) {
        this.uploadRoot =
                properties.getNormalizedUploadDir();

        this.urlPrefix =
                normalizeUrlPrefix(properties.getUrlPrefix());
    }

    /**
     * 검증된 이미지 파일 저장.
     */
    @Override
    public StoredImage store(
            long cafeId,
            MultipartFile file,
            ValidatedImage validatedImage
    ) {
        if (cafeId <= 0
                || file == null
                || validatedImage == null
                || validatedImage.extension() == null
                || !ALLOWED_EXTENSIONS.contains(
                        validatedImage.extension()
                )
                || validatedImage.size() <= 0) {

            throw invalid("유효하지 않은 이미지 저장 요청입니다.");
        }

        String storedFilename =
                UUID.randomUUID()
                + "."
                + validatedImage.extension();

        Path cafeDirectory = uploadRoot
                .resolve(Long.toString(cafeId))
                .normalize();

        Path targetPath = cafeDirectory
                .resolve(storedFilename)
                .normalize();

        validatePath(targetPath);

        boolean fileCreated = false;

        try {
            ensureSafeDirectory(uploadRoot);
            ensureSafeDirectory(cafeDirectory);

            long copied = 0;

            try (
                    InputStream inputStream =
                            file.getInputStream();

                    OutputStream outputStream =
                            Files.newOutputStream(
                                    targetPath,
                                    StandardOpenOption.CREATE_NEW,
                                    StandardOpenOption.WRITE
                            )
            ) {
                fileCreated = true;

                byte[] buffer = new byte[8192];
                int bytesRead;

                while ((bytesRead =
                        inputStream.read(buffer)) != -1) {

                    if (bytesRead >
                            validatedImage.size() - copied) {

                        throw invalid(
                                "이미지 파일 크기가 일치하지 않습니다."
                        );
                    }

                    outputStream.write(
                            buffer,
                            0,
                            bytesRead
                    );

                    copied += bytesRead;
                }

                if (copied != validatedImage.size()) {
                    throw invalid(
                            "이미지 파일 크기가 일치하지 않습니다."
                    );
                }
            }

            String imageUrl =
                    urlPrefix
                    + "/"
                    + cafeId
                    + "/"
                    + storedFilename;

            return new StoredImage(
                    imageUrl,
                    storedFilename,
                    validatedImage.originalFilename(),
                    validatedImage.contentType(),
                    copied
            );

        } catch (IOException exception) {

            if (fileCreated) {
                cleanupFailedFile(targetPath);
            }

            log.error(
                    "카페 이미지 저장 실패. cafeId={}",
                    cafeId,
                    exception
            );

            throw storageError(
                    "이미지 파일 저장에 실패했습니다."
            );

        } catch (RuntimeException exception) {

            if (fileCreated) {
                cleanupFailedFile(targetPath);
            }

            throw exception;
        }
    }

    /**
     * 저장된 이미지 파일 삭제.
     */
    @Override
    public void delete(String imageUrl) {

        Path targetPath = resolveImagePath(imageUrl);

        try {
            validateExistingDirectoryChain(
                    targetPath.getParent()
            );

            if (Files.isSymbolicLink(targetPath)) {
                throw storageError(
                        "안전하지 않은 이미지 저장 경로입니다."
                );
            }

            if (Files.exists(
                    targetPath,
                    LinkOption.NOFOLLOW_LINKS
            ) && !Files.isRegularFile(
                    targetPath,
                    LinkOption.NOFOLLOW_LINKS
            )) {
                throw storageError(
                        "올바른 이미지 파일이 아닙니다."
                );
            }

            Files.deleteIfExists(targetPath);

        } catch (IOException exception) {

            log.error(
                    "카페 이미지 삭제 실패. imageUrl={}",
                    imageUrl,
                    exception
            );

            throw storageError(
                    "이미지 파일 삭제에 실패했습니다."
            );
        }
    }

    /**
     * 이미지 파일 존재 여부 확인.
     */
    @Override
    public boolean exists(String imageUrl) {

        Path targetPath = resolveImagePath(imageUrl);

        validateExistingDirectoryChain(
                targetPath.getParent()
        );

        return Files.isRegularFile(
                targetPath,
                LinkOption.NOFOLLOW_LINKS
        );
    }

    /**
     * 이미지 URL을 실제 파일 경로로 변환.
     */
    private Path resolveImagePath(String imageUrl) {

        if (imageUrl == null
                || !imageUrl.startsWith(urlPrefix + "/")) {

            throw invalid(
                    "유효하지 않은 이미지 URL입니다."
            );
        }

        String relativePath = imageUrl.substring(
                urlPrefix.length() + 1
        );

        String[] segments = relativePath.split("/", -1);

        if (segments.length != 2) {
            throw invalid(
                    "유효하지 않은 이미지 경로입니다."
            );
        }

        String cafeId = segments[0];
        String filename = segments[1];

        if (!cafeId.matches("[1-9][0-9]{0,18}")
                || !STORED_FILENAME_PATTERN
                        .matcher(filename)
                        .matches()) {

            throw invalid(
                    "유효하지 않은 이미지 경로입니다."
            );
        }

        try {
            Long.parseLong(cafeId);

        } catch (NumberFormatException exception) {

            throw invalid(
                    "유효하지 않은 카페 ID입니다."
            );
        }

        Path targetPath = uploadRoot
                .resolve(cafeId)
                .resolve(filename)
                .normalize();

        validatePath(targetPath);

        return targetPath;
    }

    /**
     * 저장소 외부 경로 접근 차단.
     */
    private void validatePath(Path targetPath) {

        if (!targetPath.startsWith(uploadRoot)
                || targetPath.equals(uploadRoot)) {

            throw invalid(
                    "허용되지 않는 이미지 저장 경로입니다."
            );
        }
    }

    /**
     * 디렉터리 생성 및 안전성 검증.
     */
    private void ensureSafeDirectory(Path directory)
            throws IOException {

        validateExistingDirectoryChain(directory);

        Files.createDirectories(directory);

        validateExistingDirectoryChain(directory);
    }

    /**
     * 기존 디렉터리 계층의 심볼릭 링크 검사.
     */
    private void validateExistingDirectoryChain(
            Path directory
    ) {
        Path current = directory.toAbsolutePath()
                .normalize();

        while (current != null) {

            if (Files.isSymbolicLink(current)) {
                throw storageError(
                        "안전하지 않은 이미지 저장 디렉터리입니다."
                );
            }

            if (Files.exists(
                    current,
                    LinkOption.NOFOLLOW_LINKS
            ) && !Files.isDirectory(
                    current,
                    LinkOption.NOFOLLOW_LINKS
            )) {

                throw storageError(
                        "올바른 이미지 저장 디렉터리가 아닙니다."
                );
            }

            current = current.getParent();
        }
    }

    /**
     * URL 접두사 정규화.
     */
    private String normalizeUrlPrefix(String prefix) {

        if (prefix == null || prefix.isBlank()) {
            throw new IllegalArgumentException(
                    "이미지 URL 접두사가 필요합니다."
            );
        }

        String normalized = prefix.strip()
                .replaceAll("/+$", "");

        if (!normalized.matches(
                "/[a-zA-Z0-9_-]+"
                + "(/[a-zA-Z0-9_-]+)*"
        )) {

            throw new IllegalArgumentException(
                    "유효하지 않은 이미지 URL 접두사입니다."
            );
        }

        return normalized;
    }

    /**
     * 저장 실패 시 불완전한 파일 정리.
     */
    private void cleanupFailedFile(Path targetPath) {

        try {
            validateExistingDirectoryChain(
                    targetPath.getParent()
            );

            Files.deleteIfExists(targetPath);

        } catch (IOException | RuntimeException exception) {

            log.error(
                    "이미지 저장 실패 후 파일 정리 실패. path={}",
                    targetPath,
                    exception
            );
        }
    }

    private BusinessException invalid(String message) {

        return new BusinessException(
                ErrorCode.INVALID_INPUT_VALUE,
                message
        );
    }

    private BusinessException storageError(String message) {

        return new BusinessException(
                ErrorCode.INTERNAL_SERVER_ERROR,
                message
        );
    }

public Resource load(String imageUrl) {

    Path targetPath = resolveImagePath(imageUrl);

    validateExistingDirectoryChain(
            targetPath.getParent()
    );

    if (!Files.isRegularFile(
            targetPath,
            LinkOption.NOFOLLOW_LINKS
    )) {
        throw new BusinessException(
                ErrorCode.RESOURCE_NOT_FOUND,
                "이미지 파일을 찾을 수 없습니다."
        );
    }

    try {
        return new UrlResource(targetPath.toUri());

    } catch (IOException exception) {
        throw storageError(
                "이미지 파일을 읽을 수 없습니다."
        );
    }
}

}
