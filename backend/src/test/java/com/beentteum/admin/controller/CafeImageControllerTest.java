
package com.beentteum.admin.controller;

import com.beentteum.admin.repository.AdminCafeImageRepository;
import com.beentteum.admin.storage.LocalCafeImageStorage;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import com.beentteum.common.security.JwtTokenProvider;
import com.beentteum.common.security.Role;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CafeImageControllerTest {

    private static final long CAFE_ID = 1L;

    private static final String URL_PREFIX =
            "/uploads/cafes";

    private static final String UUID_FILENAME =
            "12345678-1234-1234-1234-123456789abc";

    private static final String JPEG_URL =
            URL_PREFIX + "/1/" + UUID_FILENAME + ".jpg";

    private static final String PNG_URL =
            URL_PREFIX + "/1/" + UUID_FILENAME + ".png";

    private static final String WEBP_URL =
            URL_PREFIX + "/1/" + UUID_FILENAME + ".webp";

    private static final byte[] JPEG_CONTENT = {
            (byte) 0xFF,
            (byte) 0xD8,
            (byte) 0xFF,
            (byte) 0xE0,
            0x00,
            0x10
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

    private static final byte[] WEBP_CONTENT = {
            0x52, 0x49, 0x46, 0x46,
            0x00, 0x00, 0x00, 0x00,
            0x57, 0x45, 0x42, 0x50
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private AdminCafeImageRepository imageRepository;

    @MockitoBean
    private LocalCafeImageStorage imageStorage;

    private String adminToken;

    private String userToken;

    @BeforeEach
    void setUp() {

        adminToken = jwtTokenProvider.createAccessToken(
                "25",
                Role.ADMIN
        );

        userToken = jwtTokenProvider.createAccessToken(
                "26",
                Role.USER
        );

        registerImage(
                JPEG_URL,
                JPEG_CONTENT
        );

        registerImage(
                PNG_URL,
                PNG_CONTENT
        );

        registerImage(
                WEBP_URL,
                WEBP_CONTENT
        );
    }

    // ==================================================
    // 공개 이미지 접근 권한
    // ==================================================

    @Test
    void allowsUnauthenticatedImageAccess()
            throws Exception {

        mockMvc.perform(
                get(JPEG_URL)
        )
                .andExpect(status().isOk())
                .andExpect(
                        content().bytes(JPEG_CONTENT)
                );

        verify(imageRepository)
                .existsActiveImage(
                        CAFE_ID,
                        JPEG_URL
                );

        verify(imageStorage)
                .load(JPEG_URL);
    }

    @Test
    void allowsAuthenticatedUserImageAccess()
            throws Exception {

        mockMvc.perform(
                get(JPEG_URL)
                        .header(
                                "Authorization",
                                bearer(userToken)
                        )
        )
                .andExpect(status().isOk())
                .andExpect(
                        content().bytes(JPEG_CONTENT)
                );
    }

    @Test
    void allowsAuthenticatedAdminImageAccess()
            throws Exception {

        mockMvc.perform(
                get(JPEG_URL)
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isOk())
                .andExpect(
                        content().bytes(JPEG_CONTENT)
                );
    }

    // ==================================================
    // 이미지 형식 및 응답 Content-Type
    // ==================================================

    @Test
    void returnsCorrectJpegContentType()
            throws Exception {

        mockMvc.perform(
                get(JPEG_URL)
        )
                .andExpect(status().isOk())
                .andExpect(
                        content().contentType(
                                MediaType.IMAGE_JPEG
                        )
                )
                .andExpect(
                        content().bytes(JPEG_CONTENT)
                );
    }

    @Test
    void returnsCorrectPngContentType()
            throws Exception {

        mockMvc.perform(
                get(PNG_URL)
        )
                .andExpect(status().isOk())
                .andExpect(
                        content().contentType(
                                MediaType.IMAGE_PNG
                        )
                )
                .andExpect(
                        content().bytes(PNG_CONTENT)
                );
    }

    @Test
    void returnsCorrectWebpContentType()
            throws Exception {

        mockMvc.perform(
                get(WEBP_URL)
        )
                .andExpect(status().isOk())
                .andExpect(
                        content().contentType(
                                "image/webp"
                        )
                )
                .andExpect(
                        content().bytes(WEBP_CONTENT)
                );
    }

    @Test
    void returnsCorrectContentLength()
            throws Exception {

        mockMvc.perform(
                get(JPEG_URL)
        )
                .andExpect(status().isOk())
                .andExpect(
                        header().longValue(
                                "Content-Length",
                                JPEG_CONTENT.length
                        )
                );
    }

    // ==================================================
    // 보안 응답 헤더
    // ==================================================

    @Test
    void disablesImageCaching()
            throws Exception {

        mockMvc.perform(
                get(JPEG_URL)
        )
                .andExpect(status().isOk())
                .andExpect(
                        header().string(
                                "Cache-Control",
                                containsString("no-store")
                        )
                );
    }

    @Test
    void preventsMimeTypeSniffing()
            throws Exception {

        mockMvc.perform(
                get(JPEG_URL)
        )
                .andExpect(status().isOk())
                .andExpect(
                        header().string(
                                "X-Content-Type-Options",
                                "nosniff"
                        )
                );
    }

    // ==================================================
    // DB 등록 여부 및 활성 카페 검증
    // ==================================================

    @Test
    void rejectsUnregisteredImage()
            throws Exception {

        when(imageRepository.existsActiveImage(
                CAFE_ID,
                JPEG_URL
        )).thenReturn(false);

        mockMvc.perform(
                get(JPEG_URL)
        )
                .andExpect(status().isNotFound())
                .andExpect(
                        jsonPath("$.code")
                                .value("RESOURCE_NOT_FOUND")
                );

        verifyNoInteractions(imageStorage);
    }

    @Test
    void rejectsImageOfInactiveCafe()
            throws Exception {

        // 비활성 카페의 이미지는
        // existsActiveImage()에서 false를 반환한다.

        when(imageRepository.existsActiveImage(
                CAFE_ID,
                JPEG_URL
        )).thenReturn(false);

        mockMvc.perform(
                get(JPEG_URL)
        )
                .andExpect(status().isNotFound())
                .andExpect(
                        jsonPath("$.code")
                                .value("RESOURCE_NOT_FOUND")
                );

        verifyNoInteractions(imageStorage);
    }

    @Test
    void rejectsImageUrlFromDifferentCafe()
            throws Exception {

        String otherCafeUrl =
                URL_PREFIX + "/2/"
                + UUID_FILENAME + ".jpg";

        when(imageRepository.existsActiveImage(
                2L,
                otherCafeUrl
        )).thenReturn(false);

        mockMvc.perform(
                get(otherCafeUrl)
        )
                .andExpect(status().isNotFound());

        verify(imageRepository)
                .existsActiveImage(
                        2L,
                        otherCafeUrl
                );

        verifyNoInteractions(imageStorage);
    }

    @Test
    void rejectsOrphanFileNotRegisteredInDatabase()
            throws Exception {

        when(imageRepository.existsActiveImage(
                CAFE_ID,
                JPEG_URL
        )).thenReturn(false);

        mockMvc.perform(
                get(JPEG_URL)
        )
                .andExpect(status().isNotFound());

        verify(imageStorage, never())
                .load(anyString());
    }

    // ==================================================
    // 실제 이미지 파일 조회 실패
    // ==================================================

    @Test
    void returns404WhenPhysicalFileIsMissing()
            throws Exception {

        when(imageStorage.load(JPEG_URL))
                .thenThrow(
                        new BusinessException(
                                ErrorCode.RESOURCE_NOT_FOUND,
                                "이미지 파일을 찾을 수 없습니다."
                        )
                );

        mockMvc.perform(
                get(JPEG_URL)
        )
                .andExpect(status().isNotFound())
                .andExpect(
                        jsonPath("$.code")
                                .value("RESOURCE_NOT_FOUND")
                );

        verify(imageRepository)
                .existsActiveImage(
                        CAFE_ID,
                        JPEG_URL
                );

        verify(imageStorage)
                .load(JPEG_URL);
    }

    @Test
    void returns500WhenStorageFails()
            throws Exception {

        when(imageStorage.load(JPEG_URL))
                .thenThrow(
                        new BusinessException(
                                ErrorCode.INTERNAL_SERVER_ERROR
                        )
                );

        mockMvc.perform(
                get(JPEG_URL)
        )
                .andExpect(
                        status().isInternalServerError()
                )
                .andExpect(
                        jsonPath("$.code")
                                .value("INTERNAL_SERVER_ERROR")
                );
    }

    // ==================================================
    // 잘못된 파일명 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(strings = {
            "photo.jpg",
            "photo.png",
            "photo.webp",
            "invalid-uuid.jpg",
            "12345678-1234-1234-1234-123456789abc.exe",
            "12345678-1234-1234-1234-123456789abc.svg",
            "12345678-1234-1234-1234-123456789abc.gif",
            "12345678-1234-1234-1234-123456789abc.jpeg",
            "12345678-1234-1234-1234-123456789abc.JPG",
            "12345678-1234-1234-1234-123456789abc.jpg.exe",
            "12345678-1234-1234-1234-123456789abc",
            "12345678-1234-1234-1234-123456789ab.jpg"
    })
    void rejectsInvalidFilename(String filename)
            throws Exception {

        mockMvc.perform(
                get(
                        URL_PREFIX
                        + "/1/"
                        + filename
                )
        )
                .andExpect(status().isNotFound())
                .andExpect(
                        jsonPath("$.code")
                                .value("RESOURCE_NOT_FOUND")
                );

        verifyNoInteractions(imageRepository);
        verifyNoInteractions(imageStorage);
    }

    // ==================================================
    // 잘못된 카페 ID 검증
    // ==================================================

    @ParameterizedTest
    @ValueSource(longs = {
            -100L,
            -1L,
            0L
    })
    void rejectsNonPositiveCafeId(long cafeId)
            throws Exception {

        String url =
                URL_PREFIX + "/"
                + cafeId + "/"
                + UUID_FILENAME + ".jpg";

        mockMvc.perform(
                get(url)
        )
                .andExpect(status().isNotFound())
                .andExpect(
                        jsonPath("$.code")
                                .value("RESOURCE_NOT_FOUND")
                );

        verifyNoInteractions(imageRepository);
        verifyNoInteractions(imageStorage);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "abc",
            "1.5",
            "9223372036854775808"
    })
    void rejectsInvalidCafeIdFormat(String cafeId)
            throws Exception {

        String url =
                URL_PREFIX + "/"
                + cafeId + "/"
                + UUID_FILENAME + ".jpg";

        mockMvc.perform(
                get(url)
        )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(imageRepository);
        verifyNoInteractions(imageStorage);
    }

    // ==================================================
    // 공개 조회 경로의 쓰기 요청 차단
    // ==================================================

    @Test
    void doesNotAllowUnauthenticatedPost()
            throws Exception {

        mockMvc.perform(
                post(JPEG_URL)
        )
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(imageRepository);
        verifyNoInteractions(imageStorage);
    }

    @Test
    void doesNotAllowUnauthenticatedPut()
            throws Exception {

        mockMvc.perform(
                put(JPEG_URL)
        )
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(imageRepository);
        verifyNoInteractions(imageStorage);
    }

    @Test
    void doesNotAllowUnauthenticatedDelete()
            throws Exception {

        mockMvc.perform(
                delete(JPEG_URL)
        )
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(imageRepository);
        verifyNoInteractions(imageStorage);
    }

    @Test
    void ordinaryUserCannotDeleteThroughPublicUrl()
            throws Exception {

        mockMvc.perform(
                delete(JPEG_URL)
                        .header(
                                "Authorization",
                                bearer(userToken)
                        )
        )
                .andExpect(
                        status().isMethodNotAllowed()
                );

        verifyNoInteractions(imageRepository);
        verifyNoInteractions(imageStorage);
    }

    // ==================================================
    // 공개 이미지 설정이 관리자 API 권한에 미치는 영향
    // ==================================================

    @Test
    void publicImageAccessDoesNotExposeAdminCafeApi()
            throws Exception {

        mockMvc.perform(
                get("/api/admin/cafes/1")
        )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void ordinaryUserStillCannotAccessAdminCafeApi()
            throws Exception {

        mockMvc.perform(
                get("/api/admin/cafes/1")
                        .header(
                                "Authorization",
                                bearer(userToken)
                        )
        )
                .andExpect(status().isForbidden());
    }

    // ==================================================
    // 테스트 보조 메서드
    // ==================================================

    private void registerImage(
            String imageUrl,
            byte[] content
    ) {

        when(imageRepository.existsActiveImage(
                CAFE_ID,
                imageUrl
        )).thenReturn(true);

        when(imageStorage.load(imageUrl))
                .thenReturn(
                        new ByteArrayResource(content)
                );
    }

    private String bearer(String token) {

        return "Bearer " + token;
    }
}
