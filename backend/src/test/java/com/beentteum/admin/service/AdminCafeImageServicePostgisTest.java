package com.beentteum.admin.service;

import com.beentteum.admin.config.CafeImageStorageProperties;
import com.beentteum.admin.dto.AdminCafeImageResponse;
import com.beentteum.admin.model.CafeImageType;
import com.beentteum.admin.repository.AdminCafeAuditRepository;
import com.beentteum.audit.AuditAction;
import com.beentteum.audit.repository.AuditLogRepository;
import com.beentteum.audit.service.AuditLogService;
import com.beentteum.admin.repository.AdminCafeImageRepository;
import com.beentteum.admin.repository.AdminCafeRepository;
import com.beentteum.admin.storage.CafeImageStorage;
import com.beentteum.admin.storage.LocalCafeImageStorage;
import com.beentteum.admin.validation.AdminCafeAccessValidator;
import com.beentteum.admin.validation.AdminCafeImageValidator;
import com.beentteum.admin.validation.AdminCafeWriteAccessValidator;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.unit.DataSize;

import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("db")
class AdminCafeImageServicePostgisTest {

    private static final String DB =
            "beentteum_admin_cafe_test";

    @TempDir
    Path tempDir;

    private Path uploadRoot;

    private AnnotationConfigApplicationContext context;

    private JdbcTemplate jdbc;

    private AdminCafeImageRepository imageRepository;

    private LocalCafeImageStorage storage;

    private AdminCafeImageService service;

    private FailingAuditRepository audit;

    private TransactionTemplate transactionTemplate;

    private String prefix;

    private Long adminId;

    private long cafeId;

    private long otherCafeId;

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement(proxyTargetClass = true)
    static class TxConfig {
    }

    /**
     * 실제 감사 로그를 저장한 직후 예외를 발생시켜
     * DB와 파일의 롤백 여부를 검증한다.
     */
    static class FailingAuditRepository
            extends AdminCafeAuditRepository {

        private boolean fail;

        FailingAuditRepository(
                NamedParameterJdbcTemplate jdbc
        ) {
            super(jdbc, new AuditLogService(new AuditLogRepository(jdbc), JsonMapper.builder().build()),
                    JsonMapper.builder().build());
        }

        void failNext() {
            fail = true;
        }

        @Override
        public void insertLog(
                long adminId,
                long cafeId,
                AuditAction action,
                String before,
                String after
        ) {
            super.insertLog(
                    adminId,
                    cafeId,
                    action,
                    before,
                    after
            );

            if (fail) {

                fail = false;

                throw new IllegalStateException(
                        "Injected audit failure"
                );
            }
        }
    }

    // ==================================================
    // 테스트 환경 설정
    // ==================================================

    @BeforeEach
    void setUp() {

        String password = System.getenv(
                "ADMIN_CAFE_TEST_DB_PASSWORD"
        );

        assertNotNull(
                password,
                "ADMIN_CAFE_TEST_DB_PASSWORD 환경변수가 필요합니다."
        );

        assertFalse(password.isBlank());

        var dataSource = new DriverManagerDataSource(
                "jdbc:postgresql://localhost:5432/" + DB,
                "postgres",
                password
        );

        jdbc = new JdbcTemplate(dataSource);

        assertEquals(
                DB,
                jdbc.queryForObject(
                        "SELECT current_database()",
                        String.class
                )
        );

        prefix = "ImgSvcTest-"
                + UUID.randomUUID()
                + "-";

        adminId = jdbc.queryForObject(
                """
                INSERT INTO users (
                    email,
                    password_hash,
                    role,
                    status
                )
                VALUES (
                    ?,
                    'test-only',
                    'ADMIN',
                    'ACTIVE'
                )
                RETURNING user_id
                """,
                Long.class,
                prefix + "admin@example.com"
        );

        cafeId = createCafe("Cafe-A");
        otherCafeId = createCafe("Cafe-B");

        var namedJdbc =
                new NamedParameterJdbcTemplate(dataSource);

        var transactionManager =
                new DataSourceTransactionManager(dataSource);

        transactionTemplate =
                new TransactionTemplate(transactionManager);

        var access =
                mock(AdminCafeAccessValidator.class);

        when(access.validateAdmin(adminId.toString()))
                .thenReturn(adminId);

        var mapper = JsonMapper.builder().build();

        var cafeRepository =
                new AdminCafeRepository(
                        namedJdbc,
                        mapper
                );

        imageRepository =
                new AdminCafeImageRepository(namedJdbc);

        audit =
                new FailingAuditRepository(namedJdbc);

        uploadRoot = tempDir.resolve("cafes");

        var properties =
                new CafeImageStorageProperties();

        properties.setUploadDir(uploadRoot);
        properties.setUrlPrefix("/uploads/cafes");

        storage =
                new LocalCafeImageStorage(properties);

        var validator =
                new AdminCafeImageValidator(
                        DataSize.ofMegabytes(5)
                );

        context =
                new AnnotationConfigApplicationContext();

        context.register(TxConfig.class);

        context.registerBean(
                "transactionManager",
                DataSourceTransactionManager.class,
                () -> transactionManager
        );

        context.registerBean(
                AdminCafeRepository.class,
                () -> cafeRepository
        );

        context.registerBean(
                AdminCafeImageRepository.class,
                () -> imageRepository
        );

        context.registerBean(
                AdminCafeAccessValidator.class,
                () -> access
        );

        context.registerBean(
                AdminCafeWriteAccessValidator.class,
                () -> new AdminCafeWriteAccessValidator(
                        access,
                        namedJdbc
                )
        );

        context.registerBean(
                AdminCafeImageValidator.class,
                () -> validator
        );

        context.registerBean(
                CafeImageStorage.class,
                () -> storage
        );

        context.registerBean(
                AdminCafeAuditRepository.class,
                () -> audit
        );

        context.registerBean(
                AdminCafeImageService.class
        );

        context.refresh();

        service = context.getBean(
                AdminCafeImageService.class
        );
    }

    @AfterEach
    void tearDown() {

        try {

            if (jdbc != null
                    && adminId != null
                    && prefix != null) {

                transactionTemplateForCleanup().executeWithoutResult(
                        status -> {

                            jdbc.update(
                                    """
                                    DELETE FROM admin_audit_logs
                                    WHERE admin_id = ?
                                    """,
                                    adminId
                            );

                            jdbc.update(
                                    """
                                    DELETE FROM cafe_images
                                    WHERE cafe_id IN (
                                        SELECT cafe_id
                                        FROM cafes
                                        WHERE name LIKE ?
                                    )
                                    """,
                                    prefix + "%"
                            );

                            jdbc.update(
                                    """
                                    DELETE FROM cafe_space_info
                                    WHERE cafe_id IN (
                                        SELECT cafe_id
                                        FROM cafes
                                        WHERE name LIKE ?
                                    )
                                    """,
                                    prefix + "%"
                            );

                            jdbc.update(
                                    """
                                    DELETE FROM cafes
                                    WHERE name LIKE ?
                                    """,
                                    prefix + "%"
                            );

                            jdbc.update(
                                    """
                                    DELETE FROM users
                                    WHERE user_id = ?
                                    """,
                                    adminId
                            );
                        }
                );
            }

        } finally {

            if (context != null) {
                context.close();
            }
        }
    }

    // ==================================================
    // 이미지 신규 등록 COMMIT
    // ==================================================

    @Test
    void uploadCommitsMetadataFileAndAudit()
            throws IOException {

        MockMultipartFile file =
                image("main.png", 0x123456);

        AdminCafeImageResponse result =
                upload(file);

        assertEquals(
                1L,
                imageRepository.countByCafeId(cafeId)
        );

        assertTrue(
                storage.exists(result.imageUrl())
        );

        assertStoredContent(
                result.imageUrl(),
                file.getBytes()
        );

        assertEquals(
                result,
                findImage(result)
        );

        assertEquals(
                1L,
                auditCount(AuditAction.UPDATE)
        );

        assertEquals(
                1L,
                countFiles()
        );

        assertEquals(
                1L,
                count(
                        """
                        SELECT COUNT(*)
                        FROM admin_audit_logs
                        WHERE admin_id = ?
                          AND target_id = ?
                          AND action = 'UPDATE'
                          AND jsonb_array_length(
                              before_value -> 'images'
                          ) = 0
                          AND jsonb_array_length(
                              after_value -> 'images'
                          ) = 1
                          AND after_value #>>
                              '{images,0,image_url}' = ?
                        """,
                        adminId,
                        cafeId,
                        result.imageUrl()
                )
        );
    }

    @Test
    void uploadUpdatesCafeTimestamp()
            throws IOException {

        jdbc.update(
                """
                UPDATE cafes
                SET updated_at =
                    CURRENT_TIMESTAMP - INTERVAL '1 day'
                WHERE cafe_id = ?
                """,
                cafeId
        );

        OffsetDateTime before = updatedAt();

        upload(image("main.png", 0x123456));

        assertTrue(
                updatedAt().isAfter(before)
        );
    }

    // ==================================================
    // 이미지 신규 등록 ROLLBACK
    // ==================================================

    @Test
    void uploadRollsBackDatabaseAndFile()
            throws IOException {

        MockMultipartFile file =
                image("main.png", 0x123456);

        String imageUrl = transactionTemplate.execute(
                status -> {

                    AdminCafeImageResponse result =
                            upload(file);

                    assertTrue(
                            storage.exists(
                                    result.imageUrl()
                            )
                    );

                    assertEquals(
                            1L,
                            imageRepository
                                    .countByCafeId(cafeId)
                    );

                    status.setRollbackOnly();

                    return result.imageUrl();
                }
        );

        assertNotNull(imageUrl);

        assertFalse(storage.exists(imageUrl));

        assertEquals(
                0L,
                imageRepository.countByCafeId(cafeId)
        );

        assertEquals(0L, auditCount());
        assertEquals(0L, countFiles());
    }

    @Test
    void uploadRollsBackWhenAuditFails()
            throws IOException {

        OffsetDateTime before = updatedAt();

        MockMultipartFile file =
                image("main.png", 0x123456);

        audit.failNext();

        assertThrows(
                IllegalStateException.class,
                () -> upload(file)
        );

        assertEquals(
                0L,
                imageRepository.countByCafeId(cafeId)
        );

        assertEquals(0L, countFiles());
        assertEquals(0L, auditCount());
        assertEquals(before, updatedAt());
    }

    // ==================================================
    // 이미지 교체 COMMIT
    // ==================================================

    @Test
    void replacementCommitsNewFileAndDeletesOldFile()
            throws IOException {

        AdminCafeImageResponse original =
                upload(image("old.png", 0x112233));

        MockMultipartFile newFile =
                image("new.png", 0x445566);

        AdminCafeImageResponse replaced =
                replace(original, newFile);

        assertEquals(
                original.imageId(),
                replaced.imageId()
        );

        assertEquals(
                original.createdAt(),
                replaced.createdAt()
        );

        assertEquals(
                original.imageType(),
                replaced.imageType()
        );

        assertEquals(
                original.sortOrder(),
                replaced.sortOrder()
        );

        assertNotEquals(
                original.imageUrl(),
                replaced.imageUrl()
        );

        assertFalse(
                storage.exists(original.imageUrl())
        );

        assertTrue(
                storage.exists(replaced.imageUrl())
        );

        assertStoredContent(
                replaced.imageUrl(),
                newFile.getBytes()
        );

        assertEquals(
                replaced,
                findImage(replaced)
        );

        assertEquals(1L, countFiles());

        assertEquals(
                2L,
                auditCount(AuditAction.UPDATE)
        );

        assertEquals(
                1L,
                count(
                        """
                        SELECT COUNT(*)
                        FROM admin_audit_logs
                        WHERE admin_id = ?
                          AND target_id = ?
                          AND action = 'UPDATE'
                          AND before_value #>>
                              '{images,0,image_url}' = ?
                          AND after_value #>>
                              '{images,0,image_url}' = ?
                        """,
                        adminId,
                        cafeId,
                        original.imageUrl(),
                        replaced.imageUrl()
                )
        );
    }

    @Test
    void replacementPreservesOldFileUntilCommit()
            throws IOException {

        AdminCafeImageResponse original =
                upload(image("old.png", 0x112233));

        MockMultipartFile newFile =
                image("new.png", 0x445566);

        String newUrl = transactionTemplate.execute(
                status -> {

                    AdminCafeImageResponse replaced =
                            replace(original, newFile);

                    assertTrue(
                            storage.exists(
                                    original.imageUrl()
                            )
                    );

                    assertTrue(
                            storage.exists(
                                    replaced.imageUrl()
                            )
                    );

                    return replaced.imageUrl();
                }
        );

        assertNotNull(newUrl);

        assertFalse(
                storage.exists(original.imageUrl())
        );

        assertTrue(storage.exists(newUrl));
    }

    // ==================================================
    // 이미지 교체 ROLLBACK
    // ==================================================

    @Test
    void replacementRollbackPreservesOriginalImage()
            throws IOException {

        MockMultipartFile oldFile =
                image("old.png", 0x112233);

        AdminCafeImageResponse original =
                upload(oldFile);

        MockMultipartFile newFile =
                image("new.png", 0x445566);

        OffsetDateTime before = updatedAt();

        String newUrl = transactionTemplate.execute(
                status -> {

                    AdminCafeImageResponse replaced =
                            replace(original, newFile);

                    assertTrue(
                            storage.exists(
                                    replaced.imageUrl()
                            )
                    );

                    status.setRollbackOnly();

                    return replaced.imageUrl();
                }
        );

        assertNotNull(newUrl);

        assertFalse(storage.exists(newUrl));

        assertTrue(
                storage.exists(original.imageUrl())
        );

        assertStoredContent(
                original.imageUrl(),
                oldFile.getBytes()
        );

        assertEquals(
                original,
                findImage(original)
        );

        assertEquals(1L, countFiles());
        assertEquals(1L, auditCount());
        assertEquals(before, updatedAt());

        assertEquals(
                1L,
                auditCount(AuditAction.UPDATE)
        );
    }

    @Test
    void replacementRollsBackWhenAuditFails()
            throws IOException {

        AdminCafeImageResponse original =
                upload(image("old.png", 0x112233));

        MockMultipartFile newFile =
                image("new.png", 0x445566);

        OffsetDateTime before = updatedAt();

        audit.failNext();

        assertThrows(
                IllegalStateException.class,
                () -> replace(original, newFile)
        );

        assertEquals(
                original,
                findImage(original)
        );

        assertTrue(
                storage.exists(original.imageUrl())
        );

        assertEquals(1L, countFiles());
        assertEquals(1L, auditCount());
        assertEquals(before, updatedAt());
    }

    // ==================================================
    // 이미지 삭제 COMMIT
    // ==================================================

    @Test
    void deletionCommitsMetadataAndFileRemoval()
            throws IOException {

        AdminCafeImageResponse original =
                upload(image("main.png", 0x123456));

        delete(original);

        assertTrue(
                imageRepository.findById(
                        cafeId,
                        imageId(original)
                ).isEmpty()
        );

        assertFalse(
                storage.exists(original.imageUrl())
        );

        assertEquals(0L, countFiles());

        assertEquals(
                2L,
                auditCount(AuditAction.UPDATE)
        );

        assertEquals(
                1L,
                count(
                        """
                        SELECT COUNT(*)
                        FROM admin_audit_logs
                        WHERE admin_id = ?
                          AND target_id = ?
                          AND action = 'UPDATE'
                          AND jsonb_array_length(
                              before_value -> 'images'
                          ) = 1
                          AND jsonb_array_length(
                              after_value -> 'images'
                          ) = 0
                        """,
                        adminId,
                        cafeId
                )
        );
    }

    @Test
    void deletionPreservesFileUntilCommit()
            throws IOException {

        AdminCafeImageResponse original =
                upload(image("main.png", 0x123456));

        transactionTemplate.executeWithoutResult(
                status -> {

                    delete(original);

                    assertTrue(
                            storage.exists(
                                    original.imageUrl()
                            )
                    );
                }
        );

        assertFalse(
                storage.exists(original.imageUrl())
        );
    }

    // ==================================================
    // 이미지 삭제 ROLLBACK
    // ==================================================

    @Test
    void deletionRollbackPreservesMetadataAndFile()
            throws IOException {

        AdminCafeImageResponse original =
                upload(image("main.png", 0x123456));

        OffsetDateTime before = updatedAt();

        transactionTemplate.executeWithoutResult(
                status -> {

                    delete(original);

                    assertTrue(
                            imageRepository.findById(
                                    cafeId,
                                    imageId(original)
                            ).isEmpty()
                    );

                    status.setRollbackOnly();
                }
        );

        assertEquals(
                original,
                findImage(original)
        );

        assertTrue(
                storage.exists(original.imageUrl())
        );

        assertEquals(1L, auditCount());
        assertEquals(1L, countFiles());
        assertEquals(before, updatedAt());
    }

    @Test
    void deletionRollsBackWhenAuditFails()
            throws IOException {

        AdminCafeImageResponse original =
                upload(image("main.png", 0x123456));

        OffsetDateTime before = updatedAt();

        audit.failNext();

        assertThrows(
                IllegalStateException.class,
                () -> delete(original)
        );

        assertEquals(
                original,
                findImage(original)
        );

        assertTrue(
                storage.exists(original.imageUrl())
        );

        assertEquals(1L, auditCount());
        assertEquals(1L, countFiles());
        assertEquals(before, updatedAt());
    }

    // ==================================================
    // 이미지 등록 정책
    // ==================================================

    @Test
    void rejectsDuplicateMainImage()
            throws IOException {

        AdminCafeImageResponse original =
                upload(image("main.png", 0x123456));

        MockMultipartFile duplicate =
                image("duplicate.png", 0x654321);

        assertError(
                ErrorCode.RESOURCE_CONFLICT,
                () -> upload(duplicate)
        );

        assertEquals(
                1L,
                imageRepository.countByCafeId(cafeId)
        );

        assertEquals(1L, countFiles());
        assertEquals(1L, auditCount());

        assertTrue(
                storage.exists(original.imageUrl())
        );
    }

    @Test
    void allowsOneMainAndFourAdditionalImages()
            throws IOException {

        upload(image("main.png", 0x123456));

        for (int i = 1; i <= 4; i++) {

            service.uploadImage(
                    adminId.toString(),
                    cafeId,
                    image("additional-" + i + ".png", i),
                    CafeImageType.ADDITIONAL,
                    i
            );
        }

        assertEquals(
                5L,
                imageRepository.countByCafeId(cafeId)
        );

        assertEquals(5L, countFiles());

        assertEquals(
                5L,
                auditCount(AuditAction.UPDATE)
        );
    }

    @Test
    void rejectsUploadToInactiveCafe()
            throws IOException {

        jdbc.update(
                """
                UPDATE cafes
                SET status = 'INACTIVE'
                WHERE cafe_id = ?
                """,
                cafeId
        );

        MockMultipartFile file =
                image("main.png", 0x123456);

        assertError(
                ErrorCode.RESOURCE_NOT_FOUND,
                () -> upload(file)
        );

        assertEquals(0L, countFiles());
        assertEquals(0L, auditCount());
    }

    @Test
    void rejectsUploadWhenAdminRoleChanges()
            throws IOException {

        jdbc.update(
                """
                UPDATE users
                SET role = 'USER'
                WHERE user_id = ?
                """,
                adminId
        );

        MockMultipartFile file =
                image("main.png", 0x123456);

        assertError(
                ErrorCode.ACCESS_DENIED,
                () -> upload(file)
        );

        assertEquals(0L, countFiles());
        assertEquals(0L, auditCount());
    }

    // ==================================================
    // 카페 간 이미지 분리
    // ==================================================

    @Test
    void rejectsReplacementOfAnotherCafeImage()
            throws IOException {

        AdminCafeImageResponse original =
                upload(image("main.png", 0x123456));

        MockMultipartFile file =
                image("new.png", 0x654321);

        assertError(
                ErrorCode.RESOURCE_NOT_FOUND,
                () -> service.replaceImage(
                        adminId.toString(),
                        otherCafeId,
                        imageId(original),
                        file
                )
        );

        assertEquals(
                original,
                findImage(original)
        );

        assertTrue(
                storage.exists(original.imageUrl())
        );

        assertEquals(1L, countFiles());
    }

    @Test
    void rejectsDeletionOfAnotherCafeImage()
            throws IOException {

        AdminCafeImageResponse original =
                upload(image("main.png", 0x123456));

        assertError(
                ErrorCode.RESOURCE_NOT_FOUND,
                () -> service.deleteImage(
                        adminId.toString(),
                        otherCafeId,
                        imageId(original)
                )
        );

        assertEquals(
                original,
                findImage(original)
        );

        assertTrue(
                storage.exists(original.imageUrl())
        );

        assertEquals(1L, countFiles());
    }

    @Test
    void softDeletedCafePreservesImageFileAndMetadata()
            throws IOException {

        AdminCafeImageResponse original =
                upload(image("main.png", 0x123456));

        jdbc.update(
                """
                UPDATE cafes
                SET status = 'INACTIVE'
                WHERE cafe_id = ?
                """,
                cafeId
        );

        assertFalse(
                imageRepository.existsActiveImage(
                        cafeId,
                        original.imageUrl()
                )
        );

        assertTrue(
                storage.exists(original.imageUrl())
        );

        assertEquals(
                original,
                findImage(original)
        );

        assertError(
                ErrorCode.RESOURCE_NOT_FOUND,
                () -> delete(original)
        );
    }

    // ==================================================
    // 테스트 보조 메서드
    // ==================================================

    private long createCafe(String suffix) {

        return jdbc.queryForObject(
                """
                INSERT INTO cafes (
                    name,
                    address,
                    road_address,
                    location,
                    status,
                    registration_status,
                    created_at,
                    updated_at
                )
                VALUES (
                    ?,
                    '서울특별시 성동구 행당동',
                    '서울특별시 성동구 왕십리로',
                    ST_SetSRID(
                        ST_MakePoint(127.037, 37.561),
                        4326
                    ),
                    'ACTIVE',
                    'PENDING',
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                )
                RETURNING cafe_id
                """,
                Long.class,
                prefix + suffix
        );
    }

    private MockMultipartFile image(
            String filename,
            int rgb
    ) throws IOException {

        BufferedImage bufferedImage =
                new BufferedImage(
                        2,
                        2,
                        BufferedImage.TYPE_INT_RGB
                );

        for (int x = 0; x < 2; x++) {
            for (int y = 0; y < 2; y++) {

                bufferedImage.setRGB(x, y, rgb);
            }
        }

        try (ByteArrayOutputStream output =
                     new ByteArrayOutputStream()) {

            assertTrue(
                    ImageIO.write(
                            bufferedImage,
                            "png",
                            output
                    )
            );

            return new MockMultipartFile(
                    "file",
                    filename,
                    "image/png",
                    output.toByteArray()
            );
        }
    }

    private AdminCafeImageResponse upload(
            MockMultipartFile file
    ) {
        return service.uploadImage(
                adminId.toString(),
                cafeId,
                file,
                CafeImageType.MAIN,
                0
        );
    }

    private AdminCafeImageResponse replace(
            AdminCafeImageResponse original,
            MockMultipartFile file
    ) {
        return service.replaceImage(
                adminId.toString(),
                cafeId,
                imageId(original),
                file
        );
    }

    private void delete(
            AdminCafeImageResponse original
    ) {
        service.deleteImage(
                adminId.toString(),
                cafeId,
                imageId(original)
        );
    }

    private long imageId(
            AdminCafeImageResponse response
    ) {
        return Long.parseLong(
                response.imageId()
        );
    }

    private AdminCafeImageResponse findImage(
            AdminCafeImageResponse response
    ) {
        return imageRepository.findById(
                cafeId,
                imageId(response)
        ).orElseThrow();
    }

    private long count(
            String sql,
            Object... args
    ) {
        return jdbc.queryForObject(
                sql,
                Long.class,
                args
        );
    }

    private long auditCount() {

        return count(
                """
                SELECT COUNT(*)
                FROM admin_audit_logs
                WHERE admin_id = ?
                  AND target_id = ?
                  AND target_type = 'CAFE'
                """,
                adminId,
                cafeId
        );
    }

    private long auditCount(AuditAction action) {

        return count(
                """
                SELECT COUNT(*)
                FROM admin_audit_logs
                WHERE admin_id = ?
                  AND target_id = ?
                  AND target_type = 'CAFE'
                  AND action = ?
                """,
                adminId,
                cafeId,
                action.name()
        );
    }

    private OffsetDateTime updatedAt() {

        return jdbc.queryForObject(
                """
                SELECT updated_at
                FROM cafes
                WHERE cafe_id = ?
                """,
                (rs, rowNum) -> rs.getObject(
                        "updated_at",
                        OffsetDateTime.class
                ),
                cafeId
        );
    }

    private long countFiles()
            throws IOException {

        if (!Files.exists(uploadRoot)) {
            return 0L;
        }

        try (Stream<Path> paths =
                     Files.walk(uploadRoot)) {

            return paths
                    .filter(Files::isRegularFile)
                    .count();
        }
    }

    private void assertStoredContent(
            String imageUrl,
            byte[] expected
    ) throws IOException {

        try (var inputStream =
                     storage.load(imageUrl)
                             .getInputStream()) {

            assertArrayEquals(
                    expected,
                    inputStream.readAllBytes()
            );
        }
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

    private TransactionTemplate transactionTemplateForCleanup() {

        if (transactionTemplate != null) {
            return transactionTemplate;
        }

        return new TransactionTemplate(
                new DataSourceTransactionManager(
                        jdbc.getDataSource()
                )
        );
    }
}
