
package com.beentteum.admin.repository;

import com.beentteum.admin.dto.AdminCafeImageResponse;
import com.beentteum.admin.model.CafeImageType;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 관리자 카페 이미지 메타데이터 관리 Repository.
 *
 * 실제 파일 저장 및 삭제는 CafeImageStorage에서 처리한다.
 */
@Repository
public class AdminCafeImageRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public AdminCafeImageRepository(
            NamedParameterJdbcTemplate jdbcTemplate
    ) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // ==================================================
    // 카페 이미지 전체 조회
    // ==================================================

    public List<AdminCafeImageResponse> findAllByCafeId(
            long cafeId
    ) {
        String sql = """
                SELECT
                    image_id,
                    cafe_id,
                    image_url,
                    image_type,
                    original_filename,
                    sort_order,
                    created_at
                FROM cafe_images
                WHERE cafe_id = :cafeId
                ORDER BY sort_order ASC, image_id ASC
                """;

        MapSqlParameterSource params =
                new MapSqlParameterSource()
                        .addValue("cafeId", cafeId);

        return jdbcTemplate.query(
                sql,
                params,
                this::mapImage
        );
    }

    // ==================================================
    // 특정 이미지 조회
    // ==================================================

    public Optional<AdminCafeImageResponse> findById(
            long cafeId,
            long imageId
    ) {
        String sql = """
                SELECT
                    image_id,
                    cafe_id,
                    image_url,
                    image_type,
                    original_filename,
                    sort_order,
                    created_at
                FROM cafe_images
                WHERE cafe_id = :cafeId
                  AND image_id = :imageId
                """;

        MapSqlParameterSource params =
                new MapSqlParameterSource()
                        .addValue("cafeId", cafeId)
                        .addValue("imageId", imageId);

        return jdbcTemplate.query(
                sql,
                params,
                this::mapImage
        ).stream().findFirst();
    }

    // ==================================================
    // 이미지 순서 중복 확인
    // ==================================================

    public boolean existsBySortOrder(
            long cafeId,
            int sortOrder
    ) {
        String sql = """
                SELECT EXISTS (
                    SELECT 1
                    FROM cafe_images
                    WHERE cafe_id = :cafeId
                      AND sort_order = :sortOrder
                )
                """;

        MapSqlParameterSource params =
                new MapSqlParameterSource()
                        .addValue("cafeId", cafeId)
                        .addValue("sortOrder", sortOrder);

        return Boolean.TRUE.equals(
                jdbcTemplate.queryForObject(
                        sql,
                        params,
                        Boolean.class
                )
        );
    }

    // ==================================================
    // 이미지 등록 개수 조회
    // ==================================================

    public long countByCafeId(long cafeId) {

        String sql = """
                SELECT COUNT(*)
                FROM cafe_images
                WHERE cafe_id = :cafeId
                """;

        MapSqlParameterSource params =
                new MapSqlParameterSource()
                        .addValue("cafeId", cafeId);

        Long count = jdbcTemplate.queryForObject(
                sql,
                params,
                Long.class
        );

        return count == null ? 0L : count;
    }

    // ==================================================
    // 신규 이미지 등록
    // ==================================================

    public AdminCafeImageResponse insertImage(
            long cafeId,
            String imageUrl,
            CafeImageType imageType,
            String originalFilename,
            int sortOrder
    ) {
        String sql = """
                INSERT INTO cafe_images (
                    cafe_id,
                    image_url,
                    image_type,
                    original_filename,
                    sort_order
                )
                VALUES (
                    :cafeId,
                    :imageUrl,
                    :imageType,
                    :originalFilename,
                    :sortOrder
                )
                RETURNING
                    image_id,
                    cafe_id,
                    image_url,
                    image_type,
                    original_filename,
                    sort_order,
                    created_at
                """;

        MapSqlParameterSource params =
                new MapSqlParameterSource()
                        .addValue("cafeId", cafeId)
                        .addValue("imageUrl", imageUrl)
                        .addValue("imageType", imageType.name())
                        .addValue(
                                "originalFilename",
                                originalFilename
                        )
                        .addValue("sortOrder", sortOrder);

        AdminCafeImageResponse response =
                jdbcTemplate.queryForObject(
                        sql,
                        params,
                        this::mapImage
                );

        if (response == null) {
            throw new BusinessException(
                    ErrorCode.INTERNAL_SERVER_ERROR,
                    "이미지 정보 저장에 실패했습니다."
            );
        }

        return response;
    }

    // ==================================================
    // 기존 이미지 교체
    // ==================================================

    public Optional<AdminCafeImageResponse> replaceImage(
            long cafeId,
            long imageId,
            String imageUrl,
            String originalFilename
    ) {
        String sql = """
                UPDATE cafe_images
                SET
                    image_url = :imageUrl,
                    original_filename = :originalFilename
                WHERE cafe_id = :cafeId
                  AND image_id = :imageId
                RETURNING
                    image_id,
                    cafe_id,
                    image_url,
                    image_type,
                    original_filename,
                    sort_order,
                    created_at
                """;

        MapSqlParameterSource params =
                new MapSqlParameterSource()
                        .addValue("cafeId", cafeId)
                        .addValue("imageId", imageId)
                        .addValue("imageUrl", imageUrl)
                        .addValue(
                                "originalFilename",
                                originalFilename
                        );

        return jdbcTemplate.query(
                sql,
                params,
                this::mapImage
        ).stream().findFirst();
    }

    // ==================================================
    // 이미지 메타데이터 삭제
    // ==================================================

    public int deleteImage(
            long cafeId,
            long imageId
    ) {
        String sql = """
                DELETE FROM cafe_images
                WHERE cafe_id = :cafeId
                  AND image_id = :imageId
                """;

        MapSqlParameterSource params =
                new MapSqlParameterSource()
                        .addValue("cafeId", cafeId)
                        .addValue("imageId", imageId);

        return jdbcTemplate.update(sql, params);
    }

    // ==================================================
    // 카페 수정 시각 갱신
    // ==================================================

    public int touchCafe(long cafeId) {

        String sql = """
                UPDATE cafes
                SET updated_at = CURRENT_TIMESTAMP
                WHERE cafe_id = :cafeId
                  AND status = 'ACTIVE'
                """;

        MapSqlParameterSource params =
                new MapSqlParameterSource()
                        .addValue("cafeId", cafeId);

        return jdbcTemplate.update(sql, params);
    }

    // ==================================================
    // ResultSet -> Response DTO
    // ==================================================

    private AdminCafeImageResponse mapImage(
            ResultSet rs,
            int rowNum
    ) throws SQLException {

        OffsetDateTime createdAt =
                rs.getObject(
                        "created_at",
                        OffsetDateTime.class
                );

        return new AdminCafeImageResponse(
                Long.toString(rs.getLong("image_id")),
                Long.toString(rs.getLong("cafe_id")),
                rs.getString("image_url"),
                CafeImageType.valueOf(
                        rs.getString("image_type")
                ),
                rs.getString("original_filename"),
                rs.getInt("sort_order"),
                createdAt == null
                        ? null
                        : createdAt.toInstant()
        );
    }

public boolean existsActiveImage(
        long cafeId,
        String imageUrl
) {
    String sql = """
            SELECT EXISTS (
                SELECT 1
                FROM cafe_images i
                JOIN cafes c
                    ON c.cafe_id = i.cafe_id
                WHERE i.cafe_id = :cafeId
                  AND i.image_url = :imageUrl
                  AND c.status = 'ACTIVE'
            )
            """;

    MapSqlParameterSource params =
            new MapSqlParameterSource()
                    .addValue("cafeId", cafeId)
                    .addValue("imageUrl", imageUrl);

    return Boolean.TRUE.equals(
            jdbcTemplate.queryForObject(
                    sql,
                    params,
                    Boolean.class
            )
    );
}

}
