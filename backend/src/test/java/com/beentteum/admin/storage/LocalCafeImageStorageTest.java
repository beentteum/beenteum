
package com.beentteum.admin.storage;

import com.beentteum.admin.config.CafeImageStorageProperties;
import com.beentteum.admin.storage.CafeImageStorage.StoredImage;
import com.beentteum.admin.validation.AdminCafeImageValidator;
import com.beentteum.admin.validation.AdminCafeImageValidator.ValidatedImage;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import static org.junit.jupiter.api.Assertions.*;

class LocalCafeImageStorageTest {

    private static final String URL_PREFIX =
            "/uploads/cafes";

    private static final String VALID_FILENAME =
            "12345678-1234-1234-1234-123456789abc.jpg";

    private static final byte[] JPEG_CONTENT = {
            (byte) 0xFF,
            (byte) 0xD8,
            (byte) 0xFF,
            (byte) 0xE0,
            0x00,
            0x10,
            0x01,
            0x02
    };

    private static final byte[] PNG_CONTENT = {
            (byte) 0x89,
            0x50,
            0x4E,
            0x47,
            0x0D,
            0x0A,
            0x1A,
            0x0A
    };

    @TempDir
    Path tempDir;

    private Path realTempDir;

    private Path uploadRoot;

    private LocalCafeImageStorage storage;

    private AdminCafeImageValidator validator;

    @BeforeEach
    void setUp() throws IOException {

        // Resolve only the JUnit-owned temporary directory, not storage paths.
        realTempDir = tempDir.toRealPath();
        uploadRoot = realTempDir.resolve("cafes");

        storage = createStorage(
                uploadRoot,
                URL_PREFIX
        );

        validator = new AdminCafeImageValidator(
                DataSize.ofMegabytes(5)
        );
    }

    // ==================================================
    // 정상 파일 저장
    // ==================================================

    @Test
    void storesImageSuccessfully() throws IOException {

        StoredImage result = storeJpeg(1L);

        Path storedPath = uploadRoot
                .resolve("1")
                .resolve(result.storedFilename());

        assertTrue(Files.isRegularFile(storedPath));

        assertArrayEquals(
                JPEG_CONTENT,
                Files.readAllBytes(storedPath)
        );

        assertEquals(
                "cafe.jpg",
                result.originalFilename()
        );

        assertEquals(
                "image/jpeg",
                result.contentType()
        );

        assertEquals(
                JPEG_CONTENT.length,
                result.size()
        );

        assertEquals(
                URL_PREFIX + "/1/" + result.storedFilename(),
                result.imageUrl()
        );
    }

    @Test
    void createsDirectoriesAutomatically() {

        assertFalse(Files.exists(uploadRoot));

        storeJpeg(10L);

        assertTrue(Files.isDirectory(uploadRoot));

        assertTrue(
                Files.isDirectory(
                        uploadRoot.resolve("10")
                )
        );
    }

    @Test
    void generatesUuidFilename() {

        StoredImage result = storeJpeg(1L);

        assertTrue(
                result.storedFilename().matches(
                        "[0-9a-f]{8}-[0-9a-f]{4}-"
                        + "[0-9a-f]{4}-[0-9a-f]{4}-"
                        + "[0-9a-f]{12}\\.jpg"
                )
        );

        assertNotEquals(
                result.originalFilename(),
                result.storedFilename()
        );
    }

    @Test
    void preservesValidatedPngExtension() {

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "cafe.png",
                "image/png",
                PNG_CONTENT
        );

        StoredImage result = storage.store(
                1L,
                file,
                validator.validateReplacement(file)
        );

        assertTrue(
                result.storedFilename().endsWith(".png")
        );

        assertEquals(
                "image/png",
                result.contentType()
        );
    }

    @Test
    void normalizesJpegExtension() {

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "cafe.jpeg",
                "image/jpeg",
                JPEG_CONTENT
        );

        StoredImage result = storage.store(
                1L,
                file,
                validator.validateReplacement(file)
        );

        assertTrue(
                result.storedFilename().endsWith(".jpg")
        );

        assertEquals(
                "cafe.jpeg",
                result.originalFilename()
        );
    }

    @Test
    void doesNotOverwriteSameOriginalFilename() {

        StoredImage first = storeJpeg(1L);
        StoredImage second = storeJpeg(1L);

        assertNotEquals(
                first.storedFilename(),
                second.storedFilename()
        );

        assertNotEquals(
                first.imageUrl(),
                second.imageUrl()
        );

        assertTrue(storage.exists(first.imageUrl()));
        assertTrue(storage.exists(second.imageUrl()));
    }

    @Test
    void separatesImagesByCafeId() {

        StoredImage first = storeJpeg(1L);
        StoredImage second = storeJpeg(2L);

        assertTrue(
                Files.isRegularFile(
                        uploadRoot.resolve("1")
                                .resolve(first.storedFilename())
                )
        );

        assertTrue(
                Files.isRegularFile(
                        uploadRoot.resolve("2")
                                .resolve(second.storedFilename())
                )
        );
    }

    // ==================================================
    // 이미지 존재 여부 및 조회
    // ==================================================

    @Test
    void returnsTrueForExistingImage() {

        StoredImage result = storeJpeg(1L);

        assertTrue(storage.exists(result.imageUrl()));
    }

    @Test
    void returnsFalseForMissingImage() {

        assertFalse(
                storage.exists(
                        URL_PREFIX + "/1/" + VALID_FILENAME
                )
        );
    }

    @Test
    void loadsStoredImage() throws IOException {

        StoredImage result = storeJpeg(1L);

        Resource resource =
                storage.load(result.imageUrl());

        assertTrue(resource.exists());
        assertTrue(resource.isReadable());

        try (var inputStream = resource.getInputStream()) {

            assertArrayEquals(
                    JPEG_CONTENT,
                    inputStream.readAllBytes()
            );
        }
    }

    @Test
    void rejectsLoadingMissingImage() {

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> storage.load(
                        URL_PREFIX + "/1/" + VALID_FILENAME
                )
        );

        assertEquals(
                ErrorCode.RESOURCE_NOT_FOUND,
                exception.getErrorCode()
        );
    }

    // ==================================================
    // 이미지 삭제
    // ==================================================

    @Test
    void deletesStoredImage() {

        StoredImage result = storeJpeg(1L);

        assertTrue(storage.exists(result.imageUrl()));

        storage.delete(result.imageUrl());

        assertFalse(storage.exists(result.imageUrl()));
    }

    @Test
    void deletingMissingImageIsIdempotent() {

        String missingUrl =
                URL_PREFIX + "/1/" + VALID_FILENAME;

        assertDoesNotThrow(
                () -> storage.delete(missingUrl)
        );
    }

    @Test
    void allowsRepeatedDeletion() {

        StoredImage result = storeJpeg(1L);

        storage.delete(result.imageUrl());

        assertDoesNotThrow(
                () -> storage.delete(result.imageUrl())
        );
    }

    @Test
    void deletesOnlyRequestedImage() {

        StoredImage first = storeJpeg(1L);
        StoredImage second = storeJpeg(1L);

        storage.delete(first.imageUrl());

        assertFalse(storage.exists(first.imageUrl()));
        assertTrue(storage.exists(second.imageUrl()));
    }

    @Test
    void doesNotDeleteOtherCafeImage() {

        StoredImage first = storeJpeg(1L);
        StoredImage second = storeJpeg(2L);

        storage.delete(first.imageUrl());

        assertFalse(storage.exists(first.imageUrl()));
        assertTrue(storage.exists(second.imageUrl()));
    }

    // ==================================================
    // 잘못된 저장 요청
    // ==================================================

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void rejectsInvalidCafeId(long cafeId) {

        MockMultipartFile file = jpegFile();

        assertInvalid(
                () -> storage.store(
                        cafeId,
                        file,
                        validator.validateReplacement(file)
                )
        );
    }

    @Test
    void rejectsNullFile() {

        assertInvalid(
                () -> storage.store(
                        1L,
                        null,
                        validator.validateReplacement(jpegFile())
                )
        );
    }

    @Test
    void rejectsNullValidatedImage() {

        assertInvalid(
                () -> storage.store(
                        1L,
                        jpegFile(),
                        null
                )
        );
    }

    @Test
    void rejectsUnsupportedExtension() {

        ValidatedImage invalidImage = new ValidatedImage(
                "cafe.exe",
                "exe",
                "application/octet-stream",
                JPEG_CONTENT.length
        );

        assertInvalid(
                () -> storage.store(
                        1L,
                        jpegFile(),
                        invalidImage
                )
        );
    }

    @Test
    void rejectsZeroSizeMetadata() {

        ValidatedImage invalidImage = new ValidatedImage(
                "cafe.jpg",
                "jpg",
                "image/jpeg",
                0
        );

        assertInvalid(
                () -> storage.store(
                        1L,
                        jpegFile(),
                        invalidImage
                )
        );
    }

    // ==================================================
    // URL 및 경로 보안 검증
    // ==================================================

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            " ",
            "/other/cafes/1/photo.jpg",
            "/uploads/cafes/../photo.jpg",
            "/uploads/cafes/1/../../photo.jpg",
            "/uploads/cafes/1/..\\photo.jpg",
            "/uploads/cafes/0/photo.jpg",
            "/uploads/cafes/-1/photo.jpg",
            "/uploads/cafes/abc/photo.jpg",
            "/uploads/cafes/1/photo.jpg",
            "/uploads/cafes/1/photo.exe",
            "/uploads/cafes/1/",
            "/uploads/cafes//photo.jpg",
            "/uploads/cafes/1/folder/photo.jpg",
            "https://example.com/uploads/cafes/1/photo.jpg"
    })
    void rejectsInvalidImageUrl(String imageUrl) {

        assertInvalid(
                () -> storage.exists(imageUrl)
        );

        assertInvalid(
                () -> storage.delete(imageUrl)
        );

        assertInvalid(
                () -> storage.load(imageUrl)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0",
            "-1",
            "01",
            "abc",
            "9223372036854775808"
    })
    void rejectsInvalidCafeIdInUrl(String cafeId) {

        String imageUrl =
                URL_PREFIX + "/" + cafeId
                + "/" + VALID_FILENAME;

        assertInvalid(
                () -> storage.exists(imageUrl)
        );
    }

    @Test
    void rejectsDirectoryDisguisedAsImage()
            throws IOException {

        Path directory = uploadRoot
                .resolve("1")
                .resolve(VALID_FILENAME);

        Files.createDirectories(directory);

        String imageUrl =
                URL_PREFIX + "/1/" + VALID_FILENAME;

        assertFalse(storage.exists(imageUrl));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> storage.delete(imageUrl)
        );

        assertEquals(
                ErrorCode.INTERNAL_SERVER_ERROR,
                exception.getErrorCode()
        );

        assertTrue(Files.isDirectory(directory));
    }

    // ==================================================
    // 파일 저장 실패 및 보상 정리
    // ==================================================

    @Test
    void rejectsContentLargerThanValidatedSize()
            throws IOException {

        ValidatedImage invalidMetadata =
                new ValidatedImage(
                        "cafe.jpg",
                        "jpg",
                        "image/jpeg",
                        JPEG_CONTENT.length - 1
                );

        assertInvalid(
                () -> storage.store(
                        1L,
                        jpegFile(),
                        invalidMetadata
                )
        );

        assertDirectoryEmpty(
                uploadRoot.resolve("1")
        );
    }

    @Test
    void rejectsContentSmallerThanValidatedSize()
            throws IOException {

        ValidatedImage invalidMetadata =
                new ValidatedImage(
                        "cafe.jpg",
                        "jpg",
                        "image/jpeg",
                        JPEG_CONTENT.length + 1
                );

        assertInvalid(
                () -> storage.store(
                        1L,
                        jpegFile(),
                        invalidMetadata
                )
        );

        assertDirectoryEmpty(
                uploadRoot.resolve("1")
        );
    }

    @Test
    void rejectsUploadRootThatIsRegularFile()
            throws IOException {

        Files.writeString(
                uploadRoot,
                "not a directory"
        );

        MockMultipartFile file = jpegFile();

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> storage.store(
                        1L,
                        file,
                        validator.validateReplacement(file)
                )
        );

        assertEquals(
                ErrorCode.INTERNAL_SERVER_ERROR,
                exception.getErrorCode()
        );

        assertTrue(Files.isRegularFile(uploadRoot));

        assertEquals(
                "not a directory",
                Files.readString(uploadRoot)
        );
    }

    @Test
    void rejectsCafeDirectoryThatIsRegularFile()
            throws IOException {

        Files.createDirectories(uploadRoot);

        Files.writeString(
                uploadRoot.resolve("1"),
                "not a directory"
        );

        MockMultipartFile file = jpegFile();

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> storage.store(
                        1L,
                        file,
                        validator.validateReplacement(file)
                )
        );

        assertEquals(
                ErrorCode.INTERNAL_SERVER_ERROR,
                exception.getErrorCode()
        );
    }

    // ==================================================
    // 저장소 설정 검증
    // ==================================================

    @Test
    void usesConfiguredUrlPrefix() {

        LocalCafeImageStorage customStorage =
                createStorage(
                        realTempDir.resolve("custom"),
                        "/media/cafes"
                );

        MockMultipartFile file = jpegFile();

        StoredImage result = customStorage.store(
                1L,
                file,
                validator.validateReplacement(file)
        );

        assertTrue(
                result.imageUrl().startsWith(
                        "/media/cafes/1/"
                )
        );

        assertTrue(
                customStorage.exists(result.imageUrl())
        );
    }

    @Test
    void normalizesTrailingSlashInUrlPrefix() {

        LocalCafeImageStorage customStorage =
                createStorage(
                        realTempDir.resolve("custom"),
                        "/uploads/cafes/"
                );

        MockMultipartFile file = jpegFile();

        StoredImage result = customStorage.store(
                1L,
                file,
                validator.validateReplacement(file)
        );

        assertTrue(
                result.imageUrl().startsWith(
                        "/uploads/cafes/1/"
                )
        );

        assertFalse(
                result.imageUrl().contains("//")
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            " ",
            "/",
            "uploads/cafes",
            "/uploads/../cafes",
            "/uploads/*",
            "https://example.com/uploads"
    })
    void rejectsInvalidUrlPrefix(String prefix) {

        assertThrows(
                IllegalArgumentException.class,
                () -> createStorage(
                        realTempDir.resolve("custom"),
                        prefix
                )
        );
    }

    // ==================================================
    // 테스트 보조 메서드
    // ==================================================

    @Test
    void rejectsSymbolicLinkInUploadDirectoryChain() throws IOException {
        Path actualDirectory = Files.createDirectory(realTempDir.resolve("actual"));
        Path link = realTempDir.resolve("linked");
        try {
            Files.createSymbolicLink(link, actualDirectory);
        } catch (UnsupportedOperationException | IOException | SecurityException exception) {
            org.junit.jupiter.api.Assumptions.assumeTrue(false,
                    "Symbolic link creation unavailable: " + exception.getClass().getSimpleName());
        }

        LocalCafeImageStorage linkedStorage = createStorage(link.resolve("cafes"), URL_PREFIX);
        MockMultipartFile file = jpegFile();
        BusinessException exception = assertThrows(BusinessException.class,
                () -> linkedStorage.store(1L, file, validator.validateReplacement(file)));
        assertEquals(ErrorCode.INTERNAL_SERVER_ERROR, exception.getErrorCode());
        assertFalse(Files.exists(actualDirectory.resolve("cafes")));
    }

    private LocalCafeImageStorage createStorage(
            Path root,
            String prefix
    ) {
        CafeImageStorageProperties properties =
                new CafeImageStorageProperties();

        properties.setUploadDir(root);
        properties.setUrlPrefix(prefix);

        return new LocalCafeImageStorage(properties);
    }

    private MockMultipartFile jpegFile() {

        return new MockMultipartFile(
                "file",
                "cafe.jpg",
                "image/jpeg",
                JPEG_CONTENT
        );
    }

    private StoredImage storeJpeg(long cafeId) {

        MockMultipartFile file = jpegFile();

        return storage.store(
                cafeId,
                file,
                validator.validateReplacement(file)
        );
    }

    private void assertInvalid(Runnable action) {

        BusinessException exception = assertThrows(
                BusinessException.class,
                action::run
        );

        assertEquals(
                ErrorCode.INVALID_INPUT_VALUE,
                exception.getErrorCode()
        );
    }

    private void assertDirectoryEmpty(Path directory)
            throws IOException {

        assertTrue(Files.isDirectory(directory));

        try (Stream<Path> files = Files.list(directory)) {

            assertEquals(0L, files.count());
        }
    }
}
