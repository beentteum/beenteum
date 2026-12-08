package com.beentteum.audit.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.beentteum.audit.AuditAction;
import com.beentteum.audit.AuditTargetType;
import com.beentteum.audit.repository.AuditLogRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class AuditLogServiceTest {

    private final AuditLogRepository repository = mock(AuditLogRepository.class);
    private final AuditLogService service = new AuditLogService(repository, JsonMapper.builder().build());

    @Test
    void 변경_전후_값을_JSON으로_저장한다() {
        service.record(3, AuditTargetType.REPORT, 842, AuditAction.STATUS_CHANGE,
                Map.of("status", "PENDING"), Map.of("status", "EXCLUDED"));

        verify(repository).insert(3, "REPORT", 842, "STATUS_CHANGE",
                "{\"status\":\"PENDING\"}", "{\"status\":\"EXCLUDED\"}");
    }

    @Test
    void 생성은_이전_값이_null이다() {
        service.record(3, AuditTargetType.CAFE, 7, AuditAction.CREATE, null, Map.of("name", "카페"));

        verify(repository).insert(3, "CAFE", 7, "CREATE", null, "{\"name\":\"카페\"}");
    }
}
