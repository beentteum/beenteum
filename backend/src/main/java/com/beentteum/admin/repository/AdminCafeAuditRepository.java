package com.beentteum.admin.repository;

import com.beentteum.audit.AuditAction;
import com.beentteum.audit.AuditTargetType;
import com.beentteum.audit.service.AuditLogService;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 카페 스냅샷 조회 및 공통 감사 로그 서비스 연동. */
@Repository
public class AdminCafeAuditRepository {


    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final AuditLogService auditLogService;
    private final JsonMapper jsonMapper;

    public AdminCafeAuditRepository(NamedParameterJdbcTemplate jdbcTemplate,
                                    AuditLogService auditLogService, JsonMapper jsonMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.auditLogService = auditLogService;
        this.jsonMapper = jsonMapper;
    }

    /**
     * 실제 저장된 카페 정보의 스냅샷을 조회한다.
     * Soft Delete 이후에도 조회해야 하므로 ACTIVE 조건을 사용하지 않는다.
     * 반드시 호출자의 쓰기 트랜잭션에 참여한다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public String snapshot(long cafeId) {
        String sql = """
                SELECT jsonb_build_object(
                    'cafe', (to_jsonb(c) - 'location') || jsonb_build_object(
                        'location', CASE WHEN c.location IS NULL THEN NULL
                            ELSE jsonb_build_object(
                                'lat', ST_Y(c.location),
                                'lng', ST_X(c.location)
                            ) END
                    ),
                    'spaceInfo', CASE WHEN s.cafe_id IS NULL THEN NULL
                        ELSE to_jsonb(s) END,
                    'images', COALESCE((
                        SELECT jsonb_agg(to_jsonb(i) ORDER BY i.sort_order, i.image_id)
                        FROM cafe_images i
                        WHERE i.cafe_id = c.cafe_id
                    ), '[]'::jsonb)
                )::text AS snapshot
                FROM cafes c
                LEFT JOIN cafe_space_info s ON s.cafe_id = c.cafe_id
                WHERE c.cafe_id = :cafeId
                """;
        String result = jdbcTemplate.queryForObject(sql, Map.of("cafeId", cafeId), String.class);
        if (result == null) {
            throw new IllegalStateException("카페 감사 로그 스냅샷을 생성할 수 없습니다.");
        }
        return result;
    }

    /** 변경 이력 저장 실패 시 호출자의 데이터 변경도 함께 취소된다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void insertLog(long adminId, long cafeId, AuditAction action,
                          String before, String after) {
        auditLogService.record(adminId, AuditTargetType.CAFE, cafeId, action,
                toMap(before), toMap(after));
    }

    private Map<String, Object> toMap(String snapshot) {
        return snapshot == null ? null : jsonMapper.readValue(snapshot,
                new TypeReference<Map<String, Object>>() {});
    }
}
