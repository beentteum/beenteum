
package com.beentteum.admin.validation;

import com.beentteum.admin.model.CafeImageType;
import com.beentteum.admin.validation.AdminCafeImageValidator.ValidatedImage;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import static org.junit.jupiter.api.Assertions.*;

class AdminCafeImageValidatorTest {

    private AdminCafeImageValidator validator;

    private static final byte[] JPEG_HEADER = {
            (byte) 0xFF,
            (byte) 0xD8,
            (byte) 0xFF,
            (byte) 0xE0,
            0x00,
            0x10
    };

    private static final byte[] PNG_HEADER = {
            (byte) 0x89,
            0x50,
            0x4E,
            0x47,
            0x0D,
            0x0A,
            0x1A,
            0x0A
    };

    private static final byte[] WEBP_HEADER = {
            0x52, 0x49, 0x46, 0x46,
            0x00, 0x00, 0x00, 0x00,
            0x57, 0x45, 0x42, 0x50
    };

    @BeforeEach
    void setUp() {
        validator = new AdminCafeImageValidator(
                DataSize.ofMegabytes(5)
        );
    }

    // ==================================================
    // 정상 이미지 검증
    // ==================================================

    @Test
    void acceptsJpgImage() {

        MockMultipartFile file = image(
                "cafe.jpg",
                "image/jpeg",
                JPEG_HEADER
        );

        ValidatedImage result =
                validator.validateUpload(
                        file,
                        CafeImageType.MAIN,
                        0
                );

        assertEquals("cafe.jpg", result.originalFilename());
        assertEquals("jpg", result.extension());
        assertEquals("image/jpeg", result.contentType());
        assertEquals(JPEG_HEADER.length, result.size());
    }

    @Test
    void normalizesJpegExtensionToJpg() {

        MockMultipartFile file = image(
                "cafe.jpeg",
                "image/jpeg",
                JPEG_HEADER
        );

        ValidatedImage result =
                validator.validateReplacement(file);

        assertEquals("jpeg",
                result.originalFilename()
                        .substring(
                                result.originalFilename()
                                        .lastIndexOf('.') + 1
                        ));

        assertEquals("jpg", result.extension());
    }

    @Test
    void acceptsPngImage() {

        ValidatedImage result =
                validator.validateReplacement(
                        image(
                                "cafe.png",
                                "image/png",
                                PNG_HEADER
                        )
                );

        assertEquals("png", result.extension());
        assertEquals("image/png", result.contentType());
    }

    @Test
    void acceptsWebpImage() {

        ValidatedImage result =
                validator.validateReplacement(
                        image(
                                "cafe.webp",
                                "image/webp",
                                WEBP_HEADER
                        )
                );

        assertEquals("webp", result.extension());
        assertEquals("image/webp", result.contentType());
    }

    @Test
    void acceptsUppercaseExtension() {

        ValidatedImage result =
                validator.validateReplacement(
                        image(
                                "CAFE.JPG",
                                "image/jpeg",
                                JPEG_HEADER
                        )
                );

        assertEquals("jpg", result.extension());
        assertEquals("CAFE.JPG", result.originalFilename());
    }

    @Test
    void acceptsKoreanFilename() {

        ValidatedImage result =
                validator.validateReplacement(
                        image(
                                "카페 대표 이미지.jpg",
                                "image/jpeg",
                                JPEG_HEADER
                        )
                );

        assertEquals(
                "카페 대표 이미지.jpg",
                result.originalFilename()
        );
    }

    @Test
    void acceptsExactlyMaximumFileSize() {

        byte[] content = new byte[5 * 1024 * 1024];

        System.arraycopy(
                JPEG_HEADER,
                0,
                content,
                0,
                JPEG_HEADER.length
        );

        ValidatedImage result =
                validator.validateReplacement(
                        image(
                                "maximum.jpg",
                                "image/jpeg",
                                content
                        )
                );

        assertEquals(
                5L * 1024 * 1024,
                result.size()
        );
    }

    // ==================================================
    // 파일 존재 및 크기 검증
    // ==================================================

    @Test
    void rejectsNullFile() {

        assertInvalid(
                () -> validator.validateReplacement(null)
        );
    }

    @Test
    void rejectsEmptyFile() {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                "empty.jpg",
                                "image/jpeg",
                                new byte[0]
                        )
                )
        );
    }

    @Test
    void rejectsFileLargerThanMaximumSize() {

        byte[] content =
                new byte[5 * 1024 * 1024 + 1];

        System.arraycopy(
                JPEG_HEADER,
                0,
                content,
                0,
                JPEG_HEADER.length
        );

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                "large.jpg",
                                "image/jpeg",
                                content
                        )
                )
        );
    }

    @Test
    void usesConfiguredMaximumFileSize() {

        AdminCafeImageValidator smallValidator =
                new AdminCafeImageValidator(
                        DataSize.ofBytes(5)
                );

        assertInvalid(
                () -> smallValidator.validateReplacement(
                        image(
                                "cafe.jpg",
                                "image/jpeg",
                                JPEG_HEADER
                        )
                )
        );
    }

    @Test
    void rejectsNonPositiveMaximumSize() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new AdminCafeImageValidator(
                        DataSize.ofBytes(0)
                )
        );
    }

    // ==================================================
    // 파일명 검증
    // ==================================================

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void rejectsMissingFilename(String filename) {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                filename,
                                "image/jpeg",
                                JPEG_HEADER
                        )
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "../cafe.jpg",
            "..\\cafe.jpg",
            "/uploads/cafe.jpg",
            "C:\\images\\cafe.jpg",
            "folder/cafe.jpg",
            "folder\\cafe.jpg",
            "cafe:photo.jpg",
            "cafe\nphoto.jpg",
            "cafe\tphoto.jpg"
    })
    void rejectsUnsafeFilename(String filename) {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                filename,
                                "image/jpeg",
                                JPEG_HEADER
                        )
                )
        );
    }

    @Test
    void rejectsTooLongFilename() {

        String filename = "a".repeat(252) + ".jpg";

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                filename,
                                "image/jpeg",
                                JPEG_HEADER
                        )
                )
        );
    }

    @Test
    void acceptsMaximumFilenameLength() {

        String filename = "a".repeat(251) + ".jpg";

        ValidatedImage result =
                validator.validateReplacement(
                        image(
                                filename,
                                "image/jpeg",
                                JPEG_HEADER
                        )
                );

        assertEquals(
                255,
                result.originalFilename().length()
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "cafe",
            "cafe.",
            ".jpg"
    })
    void rejectsMissingExtension(String filename) {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                filename,
                                "image/jpeg",
                                JPEG_HEADER
                        )
                )
        );
    }

    // ==================================================
    // 확장자 및 MIME Type 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "cafe.gif",
            "cafe.svg",
            "cafe.bmp",
            "cafe.exe",
            "cafe.pdf",
            "cafe.jpg.exe"
    })
    void rejectsUnsupportedExtension(String filename) {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                filename,
                                "image/jpeg",
                                JPEG_HEADER
                        )
                )
        );
    }

    @Test
    void rejectsNullContentType() {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                "cafe.jpg",
                                null,
                                JPEG_HEADER
                        )
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "image/png",
            "image/gif",
            "text/plain",
            "application/octet-stream"
    })
    void rejectsMismatchedContentType(String contentType) {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                "cafe.jpg",
                                contentType,
                                JPEG_HEADER
                        )
                )
        );
    }

    // ==================================================
    // 파일 시그니처 검증
    // ==================================================

    @Test
    void rejectsFakeJpegFile() {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                "fake.jpg",
                                "image/jpeg",
                                new byte[]{1, 2, 3, 4}
                        )
                )
        );
    }

    @Test
    void rejectsPngDisguisedAsJpeg() {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                "fake.jpg",
                                "image/jpeg",
                                PNG_HEADER
                        )
                )
        );
    }

    @Test
    void rejectsJpegDisguisedAsPng() {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                "fake.png",
                                "image/png",
                                JPEG_HEADER
                        )
                )
        );
    }

    @Test
    void rejectsFakeWebpFile() {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                "fake.webp",
                                "image/webp",
                                JPEG_HEADER
                        )
                )
        );
    }

    @Test
    void rejectsTruncatedJpegHeader() {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                "broken.jpg",
                                "image/jpeg",
                                new byte[]{
                                        (byte) 0xFF,
                                        (byte) 0xD8
                                }
                        )
                )
        );
    }

    @Test
    void rejectsTruncatedPngHeader() {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                "broken.png",
                                "image/png",
                                new byte[]{
                                        (byte) 0x89,
                                        0x50,
                                        0x4E,
                                        0x47
                                }
                        )
                )
        );
    }

    @Test
    void rejectsTruncatedWebpHeader() {

        assertInvalid(
                () -> validator.validateReplacement(
                        image(
                                "broken.webp",
                                "image/webp",
                                new byte[]{
                                        0x52,
                                        0x49,
                                        0x46,
                                        0x46
                                }
                        )
                )
        );
    }

    // ==================================================
    // 이미지 유형 및 표시 순서
    // ==================================================

    @Test
    void acceptsMainImageAtZero() {

        assertDoesNotThrow(
                () -> validator.validateImagePosition(
                        CafeImageType.MAIN,
                        0
                )
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 1, 2, 3, 4, 5})
    void rejectsInvalidMainSortOrder(int sortOrder) {

        assertInvalid(
                () -> validator.validateImagePosition(
                        CafeImageType.MAIN,
                        sortOrder
                )
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4})
    void acceptsAdditionalImageSortOrder(int sortOrder) {

        assertDoesNotThrow(
                () -> validator.validateImagePosition(
                        CafeImageType.ADDITIONAL,
                        sortOrder
                )
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 5, 100})
    void rejectsInvalidAdditionalSortOrder(int sortOrder) {

        assertInvalid(
                () -> validator.validateImagePosition(
                        CafeImageType.ADDITIONAL,
                        sortOrder
                )
        );
    }

    @Test
    void rejectsNullImageType() {

        assertInvalid(
                () -> validator.validateImagePosition(
                        null,
                        0
                )
        );
    }

    @Test
    void rejectsNullSortOrder() {

        assertInvalid(
                () -> validator.validateImagePosition(
                        CafeImageType.MAIN,
                        null
                )
        );
    }

    @Test
    void uploadRejectsInvalidImagePosition() {

        assertInvalid(
                () -> validator.validateUpload(
                        image(
                                "cafe.jpg",
                                "image/jpeg",
                                JPEG_HEADER
                        ),
                        CafeImageType.MAIN,
                        1
                )
        );
    }

    // ==================================================
    // 테스트 보조 메서드
    // ==================================================

    private MockMultipartFile image(
            String filename,
            String contentType,
            byte[] content
    ) {
        return new MockMultipartFile(
                "file",
                filename,
                contentType,
                content
        );
    }

    private void assertInvalid(Runnable action) {

        BusinessException exception =
                assertThrows(
                        BusinessException.class,
                        action::run
                );

        assertEquals(
                ErrorCode.INVALID_INPUT_VALUE,
                exception.getErrorCode()
        );
    }
}
