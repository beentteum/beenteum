
package com.beentteum.admin.storage;

import com.beentteum.admin.validation.AdminCafeImageValidator.ValidatedImage;

import org.springframework.web.multipart.MultipartFile;

/**
 * 카페 이미지 파일 저장소 인터페이스.
 *
 * 실제 저장 방식과 비즈니스 로직을 분리한다.
 */
public interface CafeImageStorage {

    /**
     * 검증된 이미지 파일을 저장한다.
     *
     * @param cafeId 카페 ID
     * @param file 업로드 이미지 파일
     * @param validatedImage 검증된 이미지 메타데이터
     * @return 저장된 이미지 정보
     */
    StoredImage store(
            long cafeId,
            MultipartFile file,
            ValidatedImage validatedImage
    );

    /**
     * 저장된 이미지 파일을 삭제한다.
     *
     * 파일이 이미 존재하지 않는 경우에도
     * 정상적으로 처리할 수 있어야 한다.
     *
     * @param imageUrl 저장된 이미지 접근 경로
     */
    void delete(String imageUrl);

    /**
     * 저장된 이미지 파일의 존재 여부를 확인한다.
     *
     * @param imageUrl 저장된 이미지 접근 경로
     * @return 파일 존재 여부
     */
    boolean exists(String imageUrl);

    /**
     * 저장이 완료된 이미지 메타데이터.
     */
    record StoredImage(
            String imageUrl,
            String storedFilename,
            String originalFilename,
            String contentType,
            long size
    ) {
    }
}
