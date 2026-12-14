
package com.beentteum.admin.repository;

import com.beentteum.admin.dto.AdminCafeImageResponse;
import com.beentteum.admin.model.CafeImageType;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import static org.junit.jupiter.api.Assertions.*;

@Tag("db")
class AdminCafeImageRepositoryPostgisTest {

    private static final String DB_URL =
            "jdbc:postgresql://localhost:5432/"
            + "beentteum_admin_cafe_test";

    private JdbcTemplate jdbcTemplate;

    private AdminCafeImageRepository repository;

    private DataSourceTransactionManager transactionManager;

    private TransactionStatus transactionStatus;

    private long cafeId;
    private long otherCafeId;

    @BeforeEach
    void setUp() {

        String password = System.getenv(
                "ADMIN_CAFE_TEST_DB_PASSWORD"
        );

        assertNotNull(
                password,
                "ADMIN_CAFE_TEST_DB_PASSWORD 환경변수가 필요합니다."
        );

        DriverManagerDataSource dataSource =
                new DriverManagerDataSource();

        dataSource.setDriverClassName(
                "org.postgresql.Driver"
        );

        dataSource.setUrl(DB_URL);
        dataSource.setUsername("postgres");
        dataSource.setPassword(password);

        jdbcTemplate = new JdbcTemplate(dataSource);

        repository = new AdminCafeImageRepository(
                new NamedParameterJdbcTemplate(dataSource)
        );

        assertEquals(
                "beentteum_admin_cafe_test",
                jdbcTemplate.queryForObject(
                        "SELECT current_database()",
                        String.class
                )
        );

        transactionManager =
                new DataSourceTransactionManager(dataSource);

        transactionStatus =
                transactionManager.getTransaction(
                        new DefaultTransactionDefinition()
                );

        List<Long> cafeIds = jdbcTemplate.queryForList(
                """
                SELECT c.cafe_id
                FROM cafes c
                WHERE c.status = 'ACTIVE'
                  AND NOT EXISTS (
                      SELECT 1
                      FROM cafe_images i
                      WHERE i.cafe_id = c.cafe_id
                  )
                ORDER BY c.cafe_id
                LIMIT 2
                FOR UPDATE OF c
                """,
                Long.class
        );

        assertTrue(
                cafeIds.size() >= 2,
                "이미지가 없는 활성 테스트 카페가 "
                + "2개 이상 필요합니다."
        );

        cafeId = cafeIds.get(0);
        otherCafeId = cafeIds.get(1);
    }

    @AfterEach
    void tearDown() {

        if (transactionManager != null
                && transactionStatus != null
                && !transactionStatus.isCompleted()) {

            transactionManager.rollback(
                    transactionStatus
            );
        }
    }

    // ==================================================
    // 이미지 등록
    // ==================================================

    @Test
    void insertsMainImage() {

        AdminCafeImageResponse result =
                insertMainImage(cafeId);

        assertNotNull(result.imageId());

        assertEquals(
                Long.toString(cafeId),
                result.cafeId()
        );

        assertEquals(
                CafeImageType.MAIN,
                result.imageType()
        );

        assertEquals(
                "main.jpg",
                result.originalFilename()
        );

        assertEquals(0, result.sortOrder());
        assertNotNull(result.createdAt());

        assertEquals(
                1L,
                repository.countByCafeId(cafeId)
        );
    }

    @Test
    void insertsAdditionalImage() {

        AdminCafeImageResponse result =
                insertAdditionalImage(cafeId, 1);

        assertEquals(
                CafeImageType.ADDITIONAL,
                result.imageType()
        );

        assertEquals(1, result.sortOrder());
    }

    @Test
    void insertsMaximumFiveImages() {

        insertMainImage(cafeId);

        for (int i = 1; i <= 4; i++) {
            insertAdditionalImage(cafeId, i);
        }

        assertEquals(
                5L,
                repository.countByCafeId(cafeId)
        );
    }

    // ==================================================
    // 이미지 조회
    // ==================================================

    @Test
    void returnsEmptyListWhenNoImagesExist() {

        assertTrue(
                repository.findAllByCafeId(cafeId)
                        .isEmpty()
        );
    }

    @Test
    void returnsImagesOrderedBySortOrder() {

        insertAdditionalImage(cafeId, 4);
        insertAdditionalImage(cafeId, 2);
        insertMainImage(cafeId);
        insertAdditionalImage(cafeId, 1);
        insertAdditionalImage(cafeId, 3);

        List<Integer> sortOrders =
                repository.findAllByCafeId(cafeId)
                        .stream()
                        .map(AdminCafeImageResponse::sortOrder)
                        .toList();

        assertEquals(
                List.of(0, 1, 2, 3, 4),
                sortOrders
        );
    }

    @Test
    void findsImageByCafeIdAndImageId() {

        AdminCafeImageResponse inserted =
                insertMainImage(cafeId);

        AdminCafeImageResponse found =
                repository.findById(
                        cafeId,
                        Long.parseLong(inserted.imageId())
                ).orElseThrow();

        assertEquals(inserted, found);
    }

    @Test
    void doesNotFindImageFromAnotherCafe() {

        AdminCafeImageResponse inserted =
                insertMainImage(otherCafeId);

        assertTrue(
                repository.findById(
                        cafeId,
                        Long.parseLong(inserted.imageId())
                ).isEmpty()
        );
    }

    @Test
    void findsOnlyImagesBelongingToRequestedCafe() {

        insertMainImage(cafeId);
        insertMainImage(otherCafeId);

        List<AdminCafeImageResponse> images =
                repository.findAllByCafeId(cafeId);

        assertEquals(1, images.size());

        assertEquals(
                Long.toString(cafeId),
                images.get(0).cafeId()
        );
    }

    // ==================================================
    // 이미지 순서 및 개수 확인
    // ==================================================

    @Test
    void detectsExistingSortOrder() {

        insertAdditionalImage(cafeId, 2);

        assertTrue(
                repository.existsBySortOrder(cafeId, 2)
        );

        assertFalse(
                repository.existsBySortOrder(cafeId, 3)
        );
    }

    @Test
    void allowsSameSortOrderForDifferentCafes() {

        insertMainImage(cafeId);
        insertMainImage(otherCafeId);

        assertTrue(
                repository.existsBySortOrder(cafeId, 0)
        );

        assertTrue(
                repository.existsBySortOrder(otherCafeId, 0)
        );
    }

    @Test
    void countsOnlyRequestedCafeImages() {

        insertMainImage(cafeId);
        insertAdditionalImage(cafeId, 1);

        insertMainImage(otherCafeId);

        assertEquals(
                2L,
                repository.countByCafeId(cafeId)
        );

        assertEquals(
                1L,
                repository.countByCafeId(otherCafeId)
        );
    }

    // ==================================================
    // DB 제약조건 검증
    // ==================================================

    @Test
    void rejectsDuplicateMainImage() {

        insertMainImage(cafeId);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> insertMainImage(cafeId)
        );
    }

    @Test
    void rejectsDuplicateAdditionalSortOrder() {

        insertAdditionalImage(cafeId, 1);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> insertAdditionalImage(cafeId, 1)
        );
    }

    @Test
    void rejectsMainImageWithInvalidSortOrder() {

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.insertImage(
                        cafeId,
                        imageUrl(cafeId),
                        CafeImageType.MAIN,
                        "invalid.jpg",
                        1
                )
        );
    }

    @Test
    void rejectsAdditionalImageWithZeroSortOrder() {

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.insertImage(
                        cafeId,
                        imageUrl(cafeId),
                        CafeImageType.ADDITIONAL,
                        "invalid.jpg",
                        0
                )
        );
    }

    @Test
    void rejectsAdditionalImageWithSortOrderAboveFour() {

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.insertImage(
                        cafeId,
                        imageUrl(cafeId),
                        CafeImageType.ADDITIONAL,
                        "invalid.jpg",
                        5
                )
        );
    }

    @Test
    void rejectsBlankImageUrl() {

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.insertImage(
                        cafeId,
                        "",
                        CafeImageType.MAIN,
                        "main.jpg",
                        0
                )
        );
    }

    @Test
    void rejectsBlankOriginalFilename() {

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.insertImage(
                        cafeId,
                        imageUrl(cafeId),
                        CafeImageType.MAIN,
                        "",
                        0
                )
        );
    }

    // ==================================================
    // 이미지 교체
    // ==================================================

    @Test
    void replacesImageAndPreservesExistingMetadata() {

        AdminCafeImageResponse original =
                insertMainImage(cafeId);

        String newUrl = imageUrl(cafeId);

        AdminCafeImageResponse replaced =
                repository.replaceImage(
                        cafeId,
                        Long.parseLong(original.imageId()),
                        newUrl,
                        "replaced.jpg"
                ).orElseThrow();

        assertEquals(
                original.imageId(),
                replaced.imageId()
        );

        assertEquals(
                original.cafeId(),
                replaced.cafeId()
        );

        assertEquals(
                original.imageType(),
                replaced.imageType()
        );

        assertEquals(
                original.sortOrder(),
                replaced.sortOrder()
        );

        assertEquals(
                original.createdAt(),
                replaced.createdAt()
        );

        assertEquals(newUrl, replaced.imageUrl());

        assertEquals(
                "replaced.jpg",
                replaced.originalFilename()
        );

        assertNotEquals(
                original.imageUrl(),
                replaced.imageUrl()
        );
    }

    @Test
    void cannotReplaceAnotherCafeImage() {

        AdminCafeImageResponse original =
                insertMainImage(otherCafeId);

        assertTrue(
                repository.replaceImage(
                        cafeId,
                        Long.parseLong(original.imageId()),
                        imageUrl(cafeId),
                        "replaced.jpg"
                ).isEmpty()
        );

        AdminCafeImageResponse unchanged =
                repository.findById(
                        otherCafeId,
                        Long.parseLong(original.imageId())
                ).orElseThrow();

        assertEquals(original, unchanged);
    }

    // ==================================================
    // 이미지 삭제
    // ==================================================

    @Test
    void deletesRequestedImage() {

        AdminCafeImageResponse inserted =
                insertMainImage(cafeId);

        long imageId =
                Long.parseLong(inserted.imageId());

        assertEquals(
                1,
                repository.deleteImage(cafeId, imageId)
        );

        assertTrue(
                repository.findById(cafeId, imageId)
                        .isEmpty()
        );

        assertEquals(
                0L,
                repository.countByCafeId(cafeId)
        );
    }

    @Test
    void returnsZeroWhenDeletingMissingImage() {

        AdminCafeImageResponse inserted =
                insertMainImage(cafeId);

        long imageId =
                Long.parseLong(inserted.imageId());

        repository.deleteImage(cafeId, imageId);

        assertEquals(
                0,
                repository.deleteImage(cafeId, imageId)
        );
    }

    @Test
    void cannotDeleteAnotherCafeImage() {

        AdminCafeImageResponse inserted =
                insertMainImage(otherCafeId);

        long imageId =
                Long.parseLong(inserted.imageId());

        assertEquals(
                0,
                repository.deleteImage(cafeId, imageId)
        );

        assertTrue(
                repository.findById(
                        otherCafeId,
                        imageId
                ).isPresent()
        );
    }

    // ==================================================
    // 공개 이미지 조회
    // ==================================================

    @Test
    void detectsRegisteredActiveCafeImage() {

        AdminCafeImageResponse inserted =
                insertMainImage(cafeId);

        assertTrue(
                repository.existsActiveImage(
                        cafeId,
                        inserted.imageUrl()
                )
        );
    }

    @Test
    void rejectsUnregisteredImageUrl() {

        assertFalse(
                repository.existsActiveImage(
                        cafeId,
                        imageUrl(cafeId)
                )
        );
    }

    @Test
    void rejectsImageUrlFromAnotherCafe() {

        AdminCafeImageResponse inserted =
                insertMainImage(otherCafeId);

        assertFalse(
                repository.existsActiveImage(
                        cafeId,
                        inserted.imageUrl()
                )
        );
    }

    @Test
    void rejectsDeletedImage() {

        AdminCafeImageResponse inserted =
                insertMainImage(cafeId);

        repository.deleteImage(
                cafeId,
                Long.parseLong(inserted.imageId())
        );

        assertFalse(
                repository.existsActiveImage(
                        cafeId,
                        inserted.imageUrl()
                )
        );
    }

    @Test
    void rejectsInactiveCafeImage() {

        AdminCafeImageResponse inserted =
                insertMainImage(cafeId);

        jdbcTemplate.update(
                """
                UPDATE cafes
                SET status = 'INACTIVE'
                WHERE cafe_id = ?
                """,
                cafeId
        );

        assertFalse(
                repository.existsActiveImage(
                        cafeId,
                        inserted.imageUrl()
                )
        );

        // 카페 비활성화 시 이미지 메타데이터는 보존한다.
        assertEquals(
                1L,
                repository.countByCafeId(cafeId)
        );
    }

    @Test
    void rejectsOldUrlAfterImageReplacement() {

        AdminCafeImageResponse inserted =
                insertMainImage(cafeId);

        String newUrl = imageUrl(cafeId);

        repository.replaceImage(
                cafeId,
                Long.parseLong(inserted.imageId()),
                newUrl,
                "replaced.jpg"
        ).orElseThrow();

        assertFalse(
                repository.existsActiveImage(
                        cafeId,
                        inserted.imageUrl()
                )
        );

        assertTrue(
                repository.existsActiveImage(
                        cafeId,
                        newUrl
                )
        );
    }

    // ==================================================
    // 카페 수정 시각 갱신
    // ==================================================

    @Test
    void updatesCafeTimestamp() {

        jdbcTemplate.update(
                """
                UPDATE cafes
                SET updated_at =
                    CURRENT_TIMESTAMP - INTERVAL '1 day'
                WHERE cafe_id = ?
                """,
                cafeId
        );

        OffsetDateTime before =
                findUpdatedAt(cafeId);

        assertEquals(
                1,
                repository.touchCafe(cafeId)
        );

        OffsetDateTime after =
                findUpdatedAt(cafeId);

        assertNotNull(after);
        assertTrue(after.isAfter(before));
    }

    @Test
    void doesNotUpdateInactiveCafeTimestamp() {

        jdbcTemplate.update(
                """
                UPDATE cafes
                SET status = 'INACTIVE',
                    updated_at =
                        CURRENT_TIMESTAMP - INTERVAL '1 day'
                WHERE cafe_id = ?
                """,
                cafeId
        );

        OffsetDateTime before =
                findUpdatedAt(cafeId);

        assertEquals(
                0,
                repository.touchCafe(cafeId)
        );

        assertEquals(
                before,
                findUpdatedAt(cafeId)
        );
    }

    // ==================================================
    // 테스트 보조 메서드
    // ==================================================

    private AdminCafeImageResponse insertMainImage(
            long targetCafeId
    ) {
        return repository.insertImage(
                targetCafeId,
                imageUrl(targetCafeId),
                CafeImageType.MAIN,
                "main.jpg",
                0
        );
    }

    private AdminCafeImageResponse insertAdditionalImage(
            long targetCafeId,
            int sortOrder
    ) {
        return repository.insertImage(
                targetCafeId,
                imageUrl(targetCafeId),
                CafeImageType.ADDITIONAL,
                "additional-" + sortOrder + ".jpg",
                sortOrder
        );
    }

    private String imageUrl(long targetCafeId) {

        return "/uploads/cafes/"
                + targetCafeId
                + "/"
                + UUID.randomUUID()
                + ".jpg";
    }

    private OffsetDateTime findUpdatedAt(long targetCafeId) {

        return jdbcTemplate.queryForObject(
                """
                SELECT updated_at
                FROM cafes
                WHERE cafe_id = ?
                """,
                (rs, rowNum) ->
                        rs.getObject(
                                "updated_at",
                                OffsetDateTime.class
                        ),
                targetCafeId
        );
    }
}
