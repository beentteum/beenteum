package com.beentteum.admin.repository;

import com.beentteum.audit.AuditAction;
import com.beentteum.audit.AuditTargetType;
import com.beentteum.audit.service.AuditLogService;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import tools.jackson.databind.json.JsonMapper;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import org.mockito.ArgumentCaptor;

class AdminCafeAuditRepositoryTest {
    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void delegatesCreateWithNestedSnapshotAndNullValues() {
        var common = mock(AuditLogService.class);
        var repository = new AdminCafeAuditRepository(mock(NamedParameterJdbcTemplate.class),
                common, JsonMapper.builder().build());
        repository.insertLog(1L, 2L, AuditAction.CREATE, null,
                "{\"cafe\":{\"name\":\"test\",\"sigungu_code\":null},\"images\":[]}");
        ArgumentCaptor<Map> after = ArgumentCaptor.forClass(Map.class);
        verify(common).record(eq(1L), eq(AuditTargetType.CAFE), eq(2L),
                eq(AuditAction.CREATE), isNull(), after.capture());
        Map cafe = (Map) after.getValue().get("cafe");
        assertEquals("test", cafe.get("name"));
        assertTrue(cafe.containsKey("sigungu_code"));
        assertNull(cafe.get("sigungu_code"));
        assertEquals(java.util.List.of(), after.getValue().get("images"));
    }
}
