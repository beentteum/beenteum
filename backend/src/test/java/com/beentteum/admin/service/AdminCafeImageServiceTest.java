package com.beentteum.admin.service;

import com.beentteum.admin.dto.AdminCafeImageResponse;
import com.beentteum.admin.model.CafeImageType;
import com.beentteum.admin.repository.AdminCafeAuditRepository;
import com.beentteum.audit.AuditAction;
import com.beentteum.admin.repository.AdminCafeImageRepository;
import com.beentteum.admin.repository.AdminCafeRepository;
import com.beentteum.admin.storage.CafeImageStorage;
import com.beentteum.admin.storage.CafeImageStorage.StoredImage;
import com.beentteum.admin.validation.AdminCafeImageValidator;
import com.beentteum.admin.validation.AdminCafeImageValidator.ValidatedImage;
import com.beentteum.admin.validation.AdminCafeWriteAccessValidator;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.mockito.InOrder;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminCafeImageServiceTest {

    private static final String USER_ID = "25";
    private static final long ADMIN_ID = 25L;
    private static final long CAFE_ID = 1L;
    private static final long IMAGE_ID = 100L;

    private static final String OLD_URL =
            "/uploads/cafes/1/"
            + "11111111-1111-1111-1111-111111111111.jpg";

    private static final String NEW_URL =
            "/uploads/cafes/1/"
            + "22222222-2222-2222-2222-222222222222.jpg";

    private static final String BEFORE =
            "{\"images\":[]}";

    private static final String AFTER =
            "{\"images\":[{\"image_id\":100}]}";

    private AdminCafeRepository cafeRepository;

    private AdminCafeImageRepository imageRepository;

    private AdminCafeWriteAccessValidator writeAccessValidator;

    private AdminCafeImageValidator imageValidator;

    private CafeImageStorage imageStorage;

    private AdminCafeAuditRepository auditRepository;

    private AdminCafeImageService service;

    private MockMultipartFile file;

    private ValidatedImage validatedImage;

    private StoredImage storedImage;

    private AdminCafeImageResponse existingImage;

    private AdminCafeImageResponse newImage;

    @BeforeEach
    void setUp() {

        cafeRepository =
                mock(AdminCafeRepository.class);

        imageRepository =
                mock(AdminCafeImageRepository.class);

        writeAccessValidator =
                mock(AdminCafeWriteAccessValidator.class);

        imageValidator =
                mock(AdminCafeImageValidator.class);

        imageStorage =
                mock(CafeImageStorage.class);

        auditRepository =
                mock(AdminCafeAuditRepository.class);

        service = new AdminCafeImageService(
                cafeRepository,
                imageRepository,
                writeAccessValidator,
                imageValidator,
                imageStorage,
                auditRepository
        );

        file = new MockMultipartFile(
                "file",
                "new.jpg",
                "image/jpeg",
                new byte[]{
                        (byte) 0xFF,
                        (byte) 0xD8,
                        (byte) 0xFF
                }
        );

        validatedImage = new ValidatedImage(
                "new.jpg",
                "jpg",
                "image/jpeg",
                file.getSize()
        );

        storedImage = new StoredImage(
                NEW_URL,
                "22222222-2222-2222-2222-222222222222.jpg",
                "new.jpg",
                "image/jpeg",
                file.getSize()
        );

        Instant createdAt =
                Instant.parse("2026-12-01T00:00:00Z");

        existingImage = new AdminCafeImageResponse(
                Long.toString(IMAGE_ID),
                Long.toString(CAFE_ID),
                OLD_URL,
                CafeImageType.MAIN,
                "old.jpg",
                0,
                createdAt
        );

        newImage = new AdminCafeImageResponse(
                Long.toString(IMAGE_ID),
                Long.toString(CAFE_ID),
                NEW_URL,
                CafeImageType.MAIN,
                "new.jpg",
                0,
                createdAt
        );

        when(writeAccessValidator.validateAndLockAdmin(USER_ID))
                .thenReturn(ADMIN_ID);

        when(cafeRepository.lockCafe(CAFE_ID))
                .thenReturn(true);

        when(imageRepository.touchCafe(CAFE_ID))
                .thenReturn(1);

        when(imageValidator.validateUpload(
                file,
                CafeImageType.MAIN,
                0
        )).thenReturn(validatedImage);

        when(imageValidator.validateReplacement(file))
                .thenReturn(validatedImage);

        when(imageStorage.store(
                CAFE_ID,
                file,
                validatedImage
        )).thenReturn(storedImage);

        when(imageRepository.findById(
                CAFE_ID,
                IMAGE_ID
        )).thenReturn(Optional.of(existingImage));

        when(imageRepository.insertImage(
                CAFE_ID,
                NEW_URL,
                CafeImageType.MAIN,
                "new.jpg",
                0
        )).thenReturn(newImage);

        when(imageRepository.replaceImage(
                CAFE_ID,
                IMAGE_ID,
                NEW_URL,
                "new.jpg"
        )).thenReturn(Optional.of(newImage));

        when(imageRepository.deleteImage(
                CAFE_ID,
                IMAGE_ID
        )).thenReturn(1);

        when(auditRepository.snapshot(CAFE_ID))
                .thenReturn(BEFORE, AFTER);

        TransactionSynchronizationManager
                .setActualTransactionActive(true);

        TransactionSynchronizationManager
                .initSynchronization();
    }

    @AfterEach
    void tearDown() {

        if (TransactionSynchronizationManager
                .isSynchronizationActive()) {

            TransactionSynchronizationManager
                    .clearSynchronization();
        }

        TransactionSynchronizationManager
                .setActualTransactionActive(false);
    }

    // ==================================================
    // 이미지 신규 등록
    // ==================================================

    @Test
    void uploadsImageSuccessfully() {

        AdminCafeImageResponse result = upload();

        assertEquals(newImage, result);

        verify(imageStorage).store(
                CAFE_ID,
                file,
                validatedImage
        );

        verify(imageRepository).insertImage(
                CAFE_ID,
                NEW_URL,
                CafeImageType.MAIN,
                "new.jpg",
                0
        );

        verify(imageRepository).touchCafe(CAFE_ID);
    }

    @Test
    void savesUploadAuditLog() {

        upload();

        verify(auditRepository).insertLog(
                ADMIN_ID,
                CAFE_ID,
                AuditAction.UPDATE,
                BEFORE,
                AFTER
        );
    }

    @Test
    void locksAdminBeforeCafe() {

        upload();

        InOrder order = inOrder(
                writeAccessValidator,
                cafeRepository,
                imageRepository,
                imageStorage
        );

        order.verify(writeAccessValidator)
                .validateAndLockAdmin(USER_ID);

        order.verify(cafeRepository)
                .lockCafe(CAFE_ID);

        order.verify(imageRepository)
                .existsBySortOrder(CAFE_ID, 0);

        order.verify(imageRepository)
                .countByCafeId(CAFE_ID);

        order.verify(imageStorage)
                .store(CAFE_ID, file, validatedImage);
    }

    @Test
    void preservesUploadedFileAfterCommit() {

        upload();

        commit();

        verify(imageStorage, never())
                .delete(NEW_URL);
    }

    @Test
    void deletesUploadedFileAfterRollback() {

        upload();

        rollback();

        verify(imageStorage)
                .delete(NEW_URL);
    }

    // ==================================================
    // 이미지 등록 실패
    // ==================================================

    @Test
    void rejectsDuplicateSortOrder() {

        when(imageRepository.existsBySortOrder(
                CAFE_ID,
                0
        )).thenReturn(true);

        assertError(
                ErrorCode.RESOURCE_CONFLICT,
                this::upload
        );

        verifyNoInteractions(imageStorage);
        verifyNoInteractions(auditRepository);
    }

    @Test
    void rejectsMaximumImageCount() {

        when(imageRepository.countByCafeId(CAFE_ID))
                .thenReturn(5L);

        assertError(
                ErrorCode.RESOURCE_CONFLICT,
                this::upload
        );

        verifyNoInteractions(imageStorage);
        verifyNoInteractions(auditRepository);
    }

    @Test
    void rejectsMissingOrInactiveCafe() {

        when(cafeRepository.lockCafe(CAFE_ID))
                .thenReturn(false);

        assertError(
                ErrorCode.RESOURCE_NOT_FOUND,
                this::upload
        );

        verifyNoInteractions(imageStorage);
        verifyNoInteractions(imageRepository);
    }

    @Test
    void rejectsUnauthorizedAdmin() {

        when(writeAccessValidator
                .validateAndLockAdmin(USER_ID))
                .thenThrow(new BusinessException(
                        ErrorCode.UNAUTHORIZED
                ));

        assertError(
                ErrorCode.UNAUTHORIZED,
                this::upload
        );

        verifyNoInteractions(cafeRepository);
        verifyNoInteractions(imageRepository);
        verifyNoInteractions(imageStorage);
    }

    @Test
    void rejectsForbiddenAdmin() {

        when(writeAccessValidator
                .validateAndLockAdmin(USER_ID))
                .thenThrow(new BusinessException(
                        ErrorCode.ACCESS_DENIED
                ));

        assertError(
                ErrorCode.ACCESS_DENIED,
                this::upload
        );

        verifyNoInteractions(cafeRepository);
        verifyNoInteractions(imageStorage);
    }

    @Test
    void rejectsInvalidImageFile() {

        when(imageValidator.validateUpload(
                file,
                CafeImageType.MAIN,
                0
        )).thenThrow(new BusinessException(
                ErrorCode.INVALID_INPUT_VALUE
        ));

        assertError(
                ErrorCode.INVALID_INPUT_VALUE,
                this::upload
        );

        verifyNoInteractions(imageStorage);
        verifyNoInteractions(cafeRepository);
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void rejectsInvalidCafeId(long cafeId) {

        assertError(
                ErrorCode.INVALID_INPUT_VALUE,
                () -> service.uploadImage(
                        USER_ID,
                        cafeId,
                        file,
                        CafeImageType.MAIN,
                        0
                )
        );

        verifyNoInteractions(imageStorage);
        verifyNoInteractions(cafeRepository);
    }

    @Test
    void doesNotInsertMetadataWhenStorageFails() {

        when(imageStorage.store(
                CAFE_ID,
                file,
                validatedImage
        )).thenThrow(new BusinessException(
                ErrorCode.INTERNAL_SERVER_ERROR
        ));

        assertError(
                ErrorCode.INTERNAL_SERVER_ERROR,
                this::upload
        );

        verify(imageRepository, never())
                .insertImage(
                        anyLong(),
                        anyString(),
                        any(CafeImageType.class),
                        anyString(),
                        anyInt()
                );

        verify(imageRepository, never())
                .touchCafe(anyLong());
    }

    @Test
    void cleansNewFileWhenInsertFails() {

        when(imageRepository.insertImage(
                CAFE_ID,
                NEW_URL,
                CafeImageType.MAIN,
                "new.jpg",
                0
        )).thenThrow(new IllegalStateException(
                "DB insert failed"
        ));

        assertThrows(
                IllegalStateException.class,
                this::upload
        );

        rollback();

        verify(imageStorage).delete(NEW_URL);
    }

    @Test
    void cleansNewFileWhenCafeTimestampUpdateFails() {

        when(imageRepository.touchCafe(CAFE_ID))
                .thenReturn(0);

        assertError(
                ErrorCode.RESOURCE_NOT_FOUND,
                this::upload
        );

        rollback();

        verify(imageStorage).delete(NEW_URL);
    }

    // ==================================================
    // 기존 이미지 교체
    // ==================================================

    @Test
    void replacesImageSuccessfully() {

        AdminCafeImageResponse result = replace();

        assertEquals(newImage, result);

        verify(imageRepository).replaceImage(
                CAFE_ID,
                IMAGE_ID,
                NEW_URL,
                "new.jpg"
        );

        verify(imageRepository).touchCafe(CAFE_ID);
    }

    @Test
    void savesReplacementAuditLog() {

        replace();

        verify(auditRepository).insertLog(
                ADMIN_ID,
                CAFE_ID,
                AuditAction.UPDATE,
                BEFORE,
                AFTER
        );
    }

    @Test
    void doesNotDeleteOldImageBeforeCommit() {

        replace();

        verify(imageStorage, never())
                .delete(OLD_URL);

        verify(imageStorage, never())
                .delete(NEW_URL);
    }

    @Test
    void deletesOldImageAfterReplacementCommit() {

        replace();

        commit();

        verify(imageStorage)
                .delete(OLD_URL);

        verify(imageStorage, never())
                .delete(NEW_URL);
    }

    @Test
    void preservesOldImageAfterReplacementRollback() {

        replace();

        rollback();

        verify(imageStorage)
                .delete(NEW_URL);

        verify(imageStorage, never())
                .delete(OLD_URL);
    }

    @Test
    void rejectsReplacementOfMissingImage() {

        when(imageRepository.findById(
                CAFE_ID,
                IMAGE_ID
        )).thenReturn(Optional.empty());

        assertError(
                ErrorCode.RESOURCE_NOT_FOUND,
                this::replace
        );

        verifyNoInteractions(imageStorage);
    }

    @Test
    void cleansNewFileWhenReplacementUpdateFails() {

        when(imageRepository.replaceImage(
                CAFE_ID,
                IMAGE_ID,
                NEW_URL,
                "new.jpg"
        )).thenReturn(Optional.empty());

        assertError(
                ErrorCode.RESOURCE_NOT_FOUND,
                this::replace
        );

        rollback();

        verify(imageStorage)
                .delete(NEW_URL);

        verify(imageStorage, never())
                .delete(OLD_URL);
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void rejectsInvalidImageIdForReplacement(long imageId) {

        assertError(
                ErrorCode.INVALID_INPUT_VALUE,
                () -> service.replaceImage(
                        USER_ID,
                        CAFE_ID,
                        imageId,
                        file
                )
        );

        verifyNoInteractions(imageStorage);
    }

    // ==================================================
    // 개별 이미지 삭제
    // ==================================================

    @Test
    void deletesImageMetadataSuccessfully() {

        delete();

        verify(imageRepository).deleteImage(
                CAFE_ID,
                IMAGE_ID
        );

        verify(imageRepository)
                .touchCafe(CAFE_ID);
    }

    @Test
    void savesDeletionAuditLog() {

        delete();

        verify(auditRepository).insertLog(
                ADMIN_ID,
                CAFE_ID,
                AuditAction.UPDATE,
                BEFORE,
                AFTER
        );
    }

    @Test
    void doesNotDeletePhysicalFileBeforeCommit() {

        delete();

        verify(imageStorage, never())
                .delete(OLD_URL);
    }

    @Test
    void deletesPhysicalFileAfterCommit() {

        delete();

        commit();

        verify(imageStorage)
                .delete(OLD_URL);
    }

    @Test
    void preservesPhysicalFileAfterDeletionRollback() {

        delete();

        rollback();

        verifyNoInteractions(imageStorage);
    }

    @Test
    void rejectsDeletionOfMissingImage() {

        when(imageRepository.findById(
                CAFE_ID,
                IMAGE_ID
        )).thenReturn(Optional.empty());

        assertError(
                ErrorCode.RESOURCE_NOT_FOUND,
                this::delete
        );

        verify(imageRepository, never())
                .deleteImage(anyLong(), anyLong());

        verifyNoInteractions(imageStorage);
    }

    @Test
    void rejectsDeletionWhenNoRowsAffected() {

        when(imageRepository.deleteImage(
                CAFE_ID,
                IMAGE_ID
        )).thenReturn(0);

        assertError(
                ErrorCode.RESOURCE_NOT_FOUND,
                this::delete
        );

        rollback();

        verifyNoInteractions(imageStorage);
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void rejectsInvalidImageIdForDeletion(long imageId) {

        assertError(
                ErrorCode.INVALID_INPUT_VALUE,
                () -> service.deleteImage(
                        USER_ID,
                        CAFE_ID,
                        imageId
                )
        );

        verifyNoInteractions(imageStorage);
    }

    // ==================================================
    // 감사 로그 실패 및 파일 보상 처리
    // ==================================================

    @Test
    void cleansNewFileWhenUploadAuditFails() {

        failAudit(AuditAction.UPDATE);

        assertThrows(
                IllegalStateException.class,
                this::upload
        );

        rollback();

        verify(imageStorage)
                .delete(NEW_URL);
    }

    @Test
    void preservesOldFileWhenReplacementAuditFails() {

        failAudit(AuditAction.UPDATE);

        assertThrows(
                IllegalStateException.class,
                this::replace
        );

        rollback();

        verify(imageStorage)
                .delete(NEW_URL);

        verify(imageStorage, never())
                .delete(OLD_URL);
    }

    @Test
    void preservesFileWhenDeletionAuditFails() {

        failAudit(AuditAction.UPDATE);

        assertThrows(
                IllegalStateException.class,
                this::delete
        );

        rollback();

        verifyNoInteractions(imageStorage);
    }

    @Test
    void doesNotPropagateCleanupFailureAfterCommit() {

        replace();

        doThrow(new BusinessException(
                ErrorCode.INTERNAL_SERVER_ERROR
        )).when(imageStorage).delete(OLD_URL);

        assertDoesNotThrow(this::commit);

        verify(imageStorage)
                .delete(OLD_URL);
    }

    @Test
    void doesNotPropagateCleanupFailureAfterRollback() {

        upload();

        doThrow(new BusinessException(
                ErrorCode.INTERNAL_SERVER_ERROR
        )).when(imageStorage).delete(NEW_URL);

        assertDoesNotThrow(this::rollback);

        verify(imageStorage)
                .delete(NEW_URL);
    }

    @Test
    void preservesFilesWhenTransactionOutcomeIsUnknown() {

        replace();

        complete(
                TransactionSynchronization.STATUS_UNKNOWN
        );

        verify(imageStorage, never())
                .delete(OLD_URL);

        verify(imageStorage, never())
                .delete(NEW_URL);
    }

    @Test
    void rejectsRequestWithoutActiveTransaction() {

        TransactionSynchronizationManager
                .clearSynchronization();

        TransactionSynchronizationManager
                .setActualTransactionActive(false);

        assertError(
                ErrorCode.INTERNAL_SERVER_ERROR,
                this::upload
        );

        verifyNoInteractions(writeAccessValidator);
        verifyNoInteractions(imageStorage);
    }

    // ==================================================
    // 테스트 보조 메서드
    // ==================================================

    private AdminCafeImageResponse upload() {

        return service.uploadImage(
                USER_ID,
                CAFE_ID,
                file,
                CafeImageType.MAIN,
                0
        );
    }

    private AdminCafeImageResponse replace() {

        return service.replaceImage(
                USER_ID,
                CAFE_ID,
                IMAGE_ID,
                file
        );
    }

    private void delete() {

        service.deleteImage(
                USER_ID,
                CAFE_ID,
                IMAGE_ID
        );
    }

    private void failAudit(AuditAction action) {

        doThrow(new IllegalStateException(
                "Audit insert failed"
        )).when(auditRepository).insertLog(
                ADMIN_ID,
                CAFE_ID,
                action,
                BEFORE,
                AFTER
        );
    }

    private void assertError(
            ErrorCode expected,
            Runnable action
    ) {
        BusinessException exception = assertThrows(
                BusinessException.class,
                action::run
        );

        assertEquals(
                expected,
                exception.getErrorCode()
        );
    }

    private void commit() {

        complete(
                TransactionSynchronization.STATUS_COMMITTED
        );
    }

    private void rollback() {

        complete(
                TransactionSynchronization.STATUS_ROLLED_BACK
        );
    }

    private void complete(int status) {

        List<TransactionSynchronization> callbacks =
                TransactionSynchronizationManager
                        .getSynchronizations();

        if (status ==
                TransactionSynchronization.STATUS_COMMITTED) {

            callbacks.forEach(
                    TransactionSynchronization::afterCommit
            );
        }

        callbacks.forEach(
                callback -> callback.afterCompletion(status)
        );

        TransactionSynchronizationManager
                .clearSynchronization();

        TransactionSynchronizationManager
                .setActualTransactionActive(false);
    }
}
