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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * 관리자 카페 이미지 관리 Service.
 *
 * 이미지 메타데이터 및 감사 로그는 DB 트랜잭션으로 관리하고,
 * 실제 파일은 트랜잭션 종료 결과에 따라 보상 처리한다.
 */
@Service
public class AdminCafeImageService {

    private static final Logger log =
            LoggerFactory.getLogger(AdminCafeImageService.class);

    private static final int MAX_IMAGE_COUNT = 5;

    private final AdminCafeRepository cafeRepository;
    private final AdminCafeImageRepository imageRepository;
    private final AdminCafeWriteAccessValidator writeAccessValidator;
    private final AdminCafeImageValidator imageValidator;
    private final CafeImageStorage imageStorage;
    private final AdminCafeAuditRepository auditRepository;

    public AdminCafeImageService(
            AdminCafeRepository cafeRepository,
            AdminCafeImageRepository imageRepository,
            AdminCafeWriteAccessValidator writeAccessValidator,
            AdminCafeImageValidator imageValidator,
            CafeImageStorage imageStorage,
            AdminCafeAuditRepository auditRepository
    ) {
        this.cafeRepository = cafeRepository;
        this.imageRepository = imageRepository;
        this.writeAccessValidator = writeAccessValidator;
        this.imageValidator = imageValidator;
        this.imageStorage = imageStorage;
        this.auditRepository = auditRepository;
    }

    // ==================================================
    // 신규 이미지 업로드
    // ==================================================

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminCafeImageResponse uploadImage(
            String userId,
            long cafeId,
            MultipartFile file,
            CafeImageType imageType,
            Integer sortOrder
    ) {
        requireActiveTransaction();

        long adminId =
                writeAccessValidator.validateAndLockAdmin(userId);

        validateCafeId(cafeId);

        ValidatedImage validatedImage =
                imageValidator.validateUpload(
                        file,
                        imageType,
                        sortOrder
                );

        lockExistingCafe(cafeId);

        if (imageRepository.existsBySortOrder(
                cafeId,
                sortOrder
        )) {
            throw new BusinessException(
                    ErrorCode.RESOURCE_CONFLICT,
                    "해당 순서에 이미 등록된 이미지가 있습니다."
            );
        }

        if (imageRepository.countByCafeId(cafeId)
                >= MAX_IMAGE_COUNT) {

            throw new BusinessException(
                    ErrorCode.RESOURCE_CONFLICT,
                    "카페 이미지는 최대 5장까지 등록할 수 있습니다."
            );
        }

        String before =
                auditRepository.snapshot(cafeId);

        StoredImage storedImage =
                storeWithRollbackCleanup(
                        cafeId,
                        file,
                        validatedImage
                );

        AdminCafeImageResponse response =
                imageRepository.insertImage(
                        cafeId,
                        storedImage.imageUrl(),
                        imageType,
                        storedImage.originalFilename(),
                        sortOrder
                );

        touchCafe(cafeId);

        saveAuditLog(
                adminId,
                cafeId,
                AuditAction.UPDATE,
                before
        );

        return response;
    }

    // ==================================================
    // 기존 이미지 교체
    // ==================================================

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminCafeImageResponse replaceImage(
            String userId,
            long cafeId,
            long imageId,
            MultipartFile file
    ) {
        requireActiveTransaction();

        long adminId =
                writeAccessValidator.validateAndLockAdmin(userId);

        validateCafeId(cafeId);
        validateImageId(imageId);

        ValidatedImage validatedImage =
                imageValidator.validateReplacement(file);

        lockExistingCafe(cafeId);

        AdminCafeImageResponse existingImage =
                findExistingImage(cafeId, imageId);

        String before =
                auditRepository.snapshot(cafeId);

        StoredImage storedImage =
                storeWithRollbackCleanup(
                        cafeId,
                        file,
                        validatedImage
                );

        AdminCafeImageResponse response =
                imageRepository.replaceImage(
                        cafeId,
                        imageId,
                        storedImage.imageUrl(),
                        storedImage.originalFilename()
                ).orElseThrow(this::imageNotFound);

        touchCafe(cafeId);

        saveAuditLog(
                adminId,
                cafeId,
                AuditAction.UPDATE,
                before
        );

        if (!existingImage.imageUrl().equals(
                storedImage.imageUrl()
        )) {
            deleteAfterCommit(
                    existingImage.imageUrl()
            );
        }

        return response;
    }

    // ==================================================
    // 개별 이미지 삭제
    // ==================================================

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deleteImage(
            String userId,
            long cafeId,
            long imageId
    ) {
        requireActiveTransaction();

        long adminId =
                writeAccessValidator.validateAndLockAdmin(userId);

        validateCafeId(cafeId);
        validateImageId(imageId);

        lockExistingCafe(cafeId);

        AdminCafeImageResponse existingImage =
                findExistingImage(cafeId, imageId);

        String before =
                auditRepository.snapshot(cafeId);

        int deletedRows =
                imageRepository.deleteImage(
                        cafeId,
                        imageId
                );

        if (deletedRows != 1) {
            throw imageNotFound();
        }

        touchCafe(cafeId);

        saveAuditLog(
                adminId,
                cafeId,
                AuditAction.UPDATE,
                before
        );

        deleteAfterCommit(
                existingImage.imageUrl()
        );
    }

    // ==================================================
    // 감사 로그 저장
    // ==================================================

    private void saveAuditLog(
            long adminId,
            long cafeId,
            AuditAction action,
            String before
    ) {
        String after =
                auditRepository.snapshot(cafeId);

        auditRepository.insertLog(
                adminId,
                cafeId,
                action,
                before,
                after
        );
    }

    // ==================================================
    // 파일 저장 및 ROLLBACK 보상 처리
    // ==================================================

    private StoredImage storeWithRollbackCleanup(
            long cafeId,
            MultipartFile file,
            ValidatedImage validatedImage
    ) {
        StoredImage storedImage =
                imageStorage.store(
                        cafeId,
                        file,
                        validatedImage
                );

        try {
            deleteAfterRollback(
                    storedImage.imageUrl()
            );

        } catch (RuntimeException exception) {

            safeDelete(
                    storedImage.imageUrl(),
                    "트랜잭션 콜백 등록 실패"
            );

            throw exception;
        }

        return storedImage;
    }

    /**
     * ROLLBACK이 확정된 경우에만 신규 파일을 삭제한다.
     */
    private void deleteAfterRollback(String imageUrl) {

        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCompletion(
                                    int status
                            ) {
                                if (status == STATUS_ROLLED_BACK) {

                                    safeDelete(
                                            imageUrl,
                                            "트랜잭션 ROLLBACK"
                                    );

                                } else if (status == STATUS_UNKNOWN) {

                                    log.error(
                                            "트랜잭션 결과 불명확. "
                                            + "파일 정합성 확인 필요. "
                                            + "imageUrl={}",
                                            imageUrl
                                    );
                                }
                            }
                        }
                );
    }

    /**
     * COMMIT 성공 이후 기존 파일을 삭제한다.
     */
    private void deleteAfterCommit(String imageUrl) {

        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCommit() {

                                safeDelete(
                                        imageUrl,
                                        "트랜잭션 COMMIT 이후 정리"
                                );
                            }

                            @Override
                            public void afterCompletion(
                                    int status
                            ) {
                                if (status == STATUS_UNKNOWN) {

                                    log.error(
                                            "트랜잭션 결과 불명확. "
                                            + "기존 파일 유지. "
                                            + "imageUrl={}",
                                            imageUrl
                                    );
                                }
                            }
                        }
                );
    }

    /**
     * 파일 정리 실패를 기록한다.
     *
     * 이미 완료된 DB 트랜잭션의 결과는 변경하지 않는다.
     */
    private void safeDelete(
            String imageUrl,
            String reason
    ) {
        try {
            imageStorage.delete(imageUrl);

        } catch (RuntimeException exception) {

            log.error(
                    "카페 이미지 파일 정리 실패. "
                    + "imageUrl={}, reason={}",
                    imageUrl,
                    reason,
                    exception
            );
        }
    }

    // ==================================================
    // 트랜잭션 및 카페 검증
    // ==================================================

    private void requireActiveTransaction() {

        if (!TransactionSynchronizationManager
                    .isActualTransactionActive()
                || !TransactionSynchronizationManager
                    .isSynchronizationActive()) {

            throw new BusinessException(
                    ErrorCode.INTERNAL_SERVER_ERROR,
                    "이미지 관리 트랜잭션이 활성화되지 않았습니다."
            );
        }
    }

    private void lockExistingCafe(long cafeId) {

        if (!cafeRepository.lockCafe(cafeId)) {
            throw cafeNotFound();
        }
    }

    private AdminCafeImageResponse findExistingImage(
            long cafeId,
            long imageId
    ) {
        return imageRepository
                .findById(cafeId, imageId)
                .orElseThrow(this::imageNotFound);
    }

    private void touchCafe(long cafeId) {

        if (imageRepository.touchCafe(cafeId) != 1) {
            throw cafeNotFound();
        }
    }

    private void validateCafeId(long cafeId) {

        if (cafeId <= 0) {
            throw new BusinessException(
                    ErrorCode.INVALID_INPUT_VALUE,
                    "유효하지 않은 카페 ID입니다."
            );
        }
    }

    private void validateImageId(long imageId) {

        if (imageId <= 0) {
            throw new BusinessException(
                    ErrorCode.INVALID_INPUT_VALUE,
                    "유효하지 않은 이미지 ID입니다."
            );
        }
    }

    private BusinessException cafeNotFound() {

        return new BusinessException(
                ErrorCode.RESOURCE_NOT_FOUND,
                "카페를 찾을 수 없습니다."
        );
    }

    private BusinessException imageNotFound() {

        return new BusinessException(
                ErrorCode.RESOURCE_NOT_FOUND,
                "카페 이미지를 찾을 수 없습니다."
        );
    }
}
