package com.beentteum.audit.service;

import com.beentteum.audit.AuditAction;
import com.beentteum.audit.AuditTargetType;
import com.beentteum.audit.repository.AuditLogRepository;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * 관리자 변경 이력 기록. 관리자가 데이터를 바꾸는 서비스에서 호출한다.
 * <pre>
 * {@code @Transactional}  // 필수: 변경과 이력이 함께 저장되거나 함께 취소된다
 * public void changeStatus(long adminId, long reportId, ...) {
 *     ... 데이터 변경 ...
 *     auditLogService.record(adminId, AuditTargetType.REPORT, reportId, AuditAction.STATUS_CHANGE,
 *             Map.of("status", "PENDING"), Map.of("status", "EXCLUDED", "reason", "중복 제보"));
 * }
 * </pre>
 * adminId 는 컨트롤러의 {@code @AuthenticationPrincipal String userId} 를 Long 으로 바꾼 값이다.
 */
@Service
public class AuditLogService {

    private final AuditLogRepository repository;
    private final JsonMapper jsonMapper;

    public AuditLogService(AuditLogRepository repository, JsonMapper jsonMapper) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
    }

    /**
     * @param before 바뀐 항목의 이전 값. 생성(CREATE)이면 null
     * @param after  바뀐 항목의 새 값(사유 포함 가능). 비밀번호·토큰 같은 민감정보는 넣지 않는다
     */
    // MANDATORY: 트랜잭션 없이 호출하면 예외. 이력만 남거나 변경만 되는 상황을 막는다
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(long adminId, AuditTargetType targetType, long targetId, AuditAction action,
                       Map<String, ?> before, Map<String, ?> after) {
        repository.insert(adminId, targetType.name(), targetId, action.name(), toJson(before), toJson(after));
    }

    private String toJson(Map<String, ?> value) {
        return value == null ? null : jsonMapper.writeValueAsString(value);
    }
}
