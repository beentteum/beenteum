
package com.beentteum.admin.controller;

import com.beentteum.admin.dto.AdminCafeImageResponse;
import com.beentteum.admin.model.CafeImageType;
import com.beentteum.admin.service.AdminCafeImageService;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import com.beentteum.common.security.JwtTokenProvider;
import com.beentteum.common.security.Role;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminCafeImageControllerTest {

    private static final String USER_ID = "25";

    private static final long CAFE_ID = 1L;

    private static final long IMAGE_ID = 100L;

    private static final String BASE_URL =
            "/api/admin/cafes/1/images";

    private static final String IMAGE_ENDPOINT =
            BASE_URL + "/100";

    private static final String IMAGE_URL =
            "/uploads/cafes/1/"
            + "12345678-1234-1234-1234-123456789abc.jpg";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private AdminCafeImageService imageService;

    private String adminToken;

    private String userToken;

    private MockMultipartFile file;

    private AdminCafeImageResponse response;

    @BeforeEach
    void setUp() {

        adminToken = jwtTokenProvider.createAccessToken(
                USER_ID,
                Role.ADMIN
        );

        userToken = jwtTokenProvider.createAccessToken(
                "26",
                Role.USER
        );

        file = new MockMultipartFile(
                "file",
                "cafe.jpg",
                "image/jpeg",
                new byte[]{
                        (byte) 0xFF,
                        (byte) 0xD8,
                        (byte) 0xFF,
                        (byte) 0xE0,
                        0x00,
                        0x10
                }
        );

        response = new AdminCafeImageResponse(
                Long.toString(IMAGE_ID),
                Long.toString(CAFE_ID),
                IMAGE_URL,
                CafeImageType.MAIN,
                "cafe.jpg",
                0,
                Instant.parse("2026-12-01T00:00:00Z")
        );

        when(imageService.uploadImage(
                eq(USER_ID),
                eq(CAFE_ID),
                any(MultipartFile.class),
                eq(CafeImageType.MAIN),
                eq(0)
        )).thenReturn(response);

        when(imageService.replaceImage(
                eq(USER_ID),
                eq(CAFE_ID),
                eq(IMAGE_ID),
                any(MultipartFile.class)
        )).thenReturn(response);
    }

    // ==================================================
    // 이미지 신규 등록
    // ==================================================

    @Test
    void uploadReturns201() throws Exception {

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", "MAIN")
                        .param("sortOrder", "0")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.data.imageId")
                        .value("100"))
                .andExpect(jsonPath("$.data.cafeId")
                        .value("1"))
                .andExpect(jsonPath("$.data.imageUrl")
                        .value(IMAGE_URL))
                .andExpect(jsonPath("$.data.imageType")
                        .value("MAIN"))
                .andExpect(jsonPath("$.data.originalFilename")
                        .value("cafe.jpg"))
                .andExpect(jsonPath("$.data.sortOrder")
                        .value(0))
                .andExpect(jsonPath("$.data.createdAt")
                        .exists());

        verify(imageService).uploadImage(
                eq(USER_ID),
                eq(CAFE_ID),
                any(MultipartFile.class),
                eq(CafeImageType.MAIN),
                eq(0)
        );
    }

    @Test
    void uploadBindsAdditionalImageParameters()
            throws Exception {

        AdminCafeImageResponse additionalResponse =
                new AdminCafeImageResponse(
                        "101",
                        "1",
                        IMAGE_URL,
                        CafeImageType.ADDITIONAL,
                        "cafe.jpg",
                        2,
                        Instant.parse(
                                "2026-12-01T00:00:00Z"
                        )
                );

        when(imageService.uploadImage(
                eq(USER_ID),
                eq(CAFE_ID),
                any(MultipartFile.class),
                eq(CafeImageType.ADDITIONAL),
                eq(2)
        )).thenReturn(additionalResponse);

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", "ADDITIONAL")
                        .param("sortOrder", "2")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.imageType")
                        .value("ADDITIONAL"))
                .andExpect(jsonPath("$.data.sortOrder")
                        .value(2));

        verify(imageService).uploadImage(
                eq(USER_ID),
                eq(CAFE_ID),
                any(MultipartFile.class),
                eq(CafeImageType.ADDITIONAL),
                eq(2)
        );
    }

    // ==================================================
    // 이미지 교체 및 삭제
    // ==================================================

    @Test
    void replacementReturns200() throws Exception {

        mockMvc.perform(
                multipart(
                        HttpMethod.PUT,
                        IMAGE_ENDPOINT
                )
                        .file(file)
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.data.imageId")
                        .value("100"))
                .andExpect(jsonPath("$.data.cafeId")
                        .value("1"))
                .andExpect(jsonPath("$.data.imageUrl")
                        .value(IMAGE_URL));

        verify(imageService).replaceImage(
                eq(USER_ID),
                eq(CAFE_ID),
                eq(IMAGE_ID),
                any(MultipartFile.class)
        );
    }

    @Test
    void deletionReturnsCommonResponse()
            throws Exception {

        mockMvc.perform(
                delete(IMAGE_ENDPOINT)
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message")
                        .value(
                                "요청이 성공적으로 처리되었습니다."
                        ))
                .andExpect(jsonPath("$.data")
                        .doesNotExist());

        verify(imageService).deleteImage(
                USER_ID,
                CAFE_ID,
                IMAGE_ID
        );
    }

    // ==================================================
    // 인증 및 인가
    // ==================================================

    @Test
    void unauthenticatedUploadReturns401()
            throws Exception {

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", "MAIN")
                        .param("sortOrder", "0")
        )
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code")
                        .value("UNAUTHORIZED"));

        verifyNoInteractions(imageService);
    }

    @Test
    void unauthenticatedReplacementReturns401()
            throws Exception {

        mockMvc.perform(
                multipart(
                        HttpMethod.PUT,
                        IMAGE_ENDPOINT
                ).file(file)
        )
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(imageService);
    }

    @Test
    void unauthenticatedDeletionReturns401()
            throws Exception {

        mockMvc.perform(
                delete(IMAGE_ENDPOINT)
        )
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(imageService);
    }

    @Test
    void ordinaryUserCannotUploadImage()
            throws Exception {

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", "MAIN")
                        .param("sortOrder", "0")
                        .header(
                                "Authorization",
                                bearer(userToken)
                        )
        )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code")
                        .value("ACCESS_DENIED"));

        verifyNoInteractions(imageService);
    }

    @Test
    void ordinaryUserCannotReplaceImage()
            throws Exception {

        mockMvc.perform(
                multipart(
                        HttpMethod.PUT,
                        IMAGE_ENDPOINT
                )
                        .file(file)
                        .header(
                                "Authorization",
                                bearer(userToken)
                        )
        )
                .andExpect(status().isForbidden());

        verifyNoInteractions(imageService);
    }

    @Test
    void ordinaryUserCannotDeleteImage()
            throws Exception {

        mockMvc.perform(
                delete(IMAGE_ENDPOINT)
                        .header(
                                "Authorization",
                                bearer(userToken)
                        )
        )
                .andExpect(status().isForbidden());

        verifyNoInteractions(imageService);
    }

    @Test
    void malformedJwtIsRejected()
            throws Exception {

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", "MAIN")
                        .param("sortOrder", "0")
                        .header(
                                "Authorization",
                                "Bearer invalid.jwt.token"
                        )
        )
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(imageService);
    }

    // ==================================================
    // 필수 파라미터 및 요청 형식
    // ==================================================

    @Test
    void rejectsUploadWithoutFile()
            throws Exception {

        mockMvc.perform(
                multipart(BASE_URL)
                        .param("imageType", "MAIN")
                        .param("sortOrder", "0")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(imageService);
    }

    @Test
    void rejectsUploadWithoutImageType()
            throws Exception {

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("sortOrder", "0")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(imageService);
    }

    @Test
    void rejectsUploadWithoutSortOrder()
            throws Exception {

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", "MAIN")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(imageService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "UNKNOWN",
            "main",
            "INVALID"
    })
    void rejectsInvalidImageType(String imageType)
            throws Exception {

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", imageType)
                        .param("sortOrder", "0")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(imageService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "abc",
            "1.5",
            "2147483648"
    })
    void rejectsInvalidSortOrderFormat(String sortOrder)
            throws Exception {

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", "MAIN")
                        .param("sortOrder", sortOrder)
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(imageService);
    }

    @Test
    void rejectsReplacementWithoutFile()
            throws Exception {

        mockMvc.perform(
                multipart(
                        HttpMethod.PUT,
                        IMAGE_ENDPOINT
                )
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(imageService);
    }

    @Test
    void rejectsInvalidCafeIdFormat()
            throws Exception {

        mockMvc.perform(
                multipart(
                        "/api/admin/cafes/abc/images"
                )
                        .file(file)
                        .param("imageType", "MAIN")
                        .param("sortOrder", "0")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(imageService);
    }

    @Test
    void rejectsInvalidImageIdFormat()
            throws Exception {

        mockMvc.perform(
                delete(BASE_URL + "/abc")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(imageService);
    }

    @Test
    void rejectsJsonUploadRequest()
            throws Exception {

        mockMvc.perform(
                post(BASE_URL)
                        .contentType(
                                MediaType.APPLICATION_JSON
                        )
                        .content("""
                                {
                                    "imageType": "MAIN",
                                    "sortOrder": 0
                                }
                                """)
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(
                        status().isUnsupportedMediaType()
                );

        verifyNoInteractions(imageService);
    }

    @Test
    void rejectsJsonReplacementRequest()
            throws Exception {

        mockMvc.perform(
                put(IMAGE_ENDPOINT)
                        .contentType(
                                MediaType.APPLICATION_JSON
                        )
                        .content("{}")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(
                        status().isUnsupportedMediaType()
                );

        verifyNoInteractions(imageService);
    }

    // ==================================================
    // Service 비즈니스 예외
    // ==================================================

    @Test
    void invalidImageReturns400()
            throws Exception {

        failUpload(ErrorCode.INVALID_INPUT_VALUE);

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", "MAIN")
                        .param("sortOrder", "0")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_INPUT_VALUE"));
    }

    @Test
    void databasePermissionRejectionReturns403()
            throws Exception {

        failUpload(ErrorCode.ACCESS_DENIED);

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", "MAIN")
                        .param("sortOrder", "0")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code")
                        .value("ACCESS_DENIED"));
    }

    @Test
    void missingCafeReturns404()
            throws Exception {

        failUpload(ErrorCode.RESOURCE_NOT_FOUND);

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", "MAIN")
                        .param("sortOrder", "0")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void duplicateImageReturns409()
            throws Exception {

        failUpload(ErrorCode.RESOURCE_CONFLICT);

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", "MAIN")
                        .param("sortOrder", "0")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                        .value("RESOURCE_CONFLICT"));
    }

    @Test
    void storageFailureReturns500()
            throws Exception {

        failUpload(ErrorCode.INTERNAL_SERVER_ERROR);

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", "MAIN")
                        .param("sortOrder", "0")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(
                        status().isInternalServerError()
                )
                .andExpect(jsonPath("$.code")
                        .value("INTERNAL_SERVER_ERROR"));
    }

    @Test
    void replacementOfMissingImageReturns404()
            throws Exception {

        when(imageService.replaceImage(
                eq(USER_ID),
                eq(CAFE_ID),
                eq(IMAGE_ID),
                any(MultipartFile.class)
        )).thenThrow(
                new BusinessException(
                        ErrorCode.RESOURCE_NOT_FOUND
                )
        );

        mockMvc.perform(
                multipart(
                        HttpMethod.PUT,
                        IMAGE_ENDPOINT
                )
                        .file(file)
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void deletionOfMissingImageReturns404()
            throws Exception {

        doThrow(
                new BusinessException(
                        ErrorCode.RESOURCE_NOT_FOUND
                )
        ).when(imageService).deleteImage(
                USER_ID,
                CAFE_ID,
                IMAGE_ID
        );

        mockMvc.perform(
                delete(IMAGE_ENDPOINT)
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("RESOURCE_NOT_FOUND"));
    }

    // ==================================================
    // Multipart 최대 크기 초과 예외 응답
    // ==================================================

    @Test
    void uploadSizeExceptionReturns413()
            throws Exception {

        when(imageService.uploadImage(
                eq(USER_ID),
                eq(CAFE_ID),
                any(MultipartFile.class),
                eq(CafeImageType.MAIN),
                eq(0)
        )).thenThrow(
                new MaxUploadSizeExceededException(
                        5L * 1024 * 1024
                )
        );

        mockMvc.perform(
                multipart(BASE_URL)
                        .file(file)
                        .param("imageType", "MAIN")
                        .param("sortOrder", "0")
                        .header(
                                "Authorization",
                                bearer(adminToken)
                        )
        )
                .andExpect(status().is(413))
                .andExpect(jsonPath("$.status")
                        .value(413))
                .andExpect(jsonPath("$.code")
                        .value("FILE_SIZE_EXCEEDED"));
    }

    // ==================================================
    // 테스트 보조 메서드
    // ==================================================

    private String bearer(String token) {

        return "Bearer " + token;
    }

    private void failUpload(ErrorCode errorCode) {

        when(imageService.uploadImage(
                eq(USER_ID),
                eq(CAFE_ID),
                any(MultipartFile.class),
                eq(CafeImageType.MAIN),
                eq(0)
        )).thenThrow(
                new BusinessException(errorCode)
        );
    }
}
