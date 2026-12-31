package com.beentteum.admin.report;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.beentteum.admin.analysis.AdminAnalysisService;
import com.beentteum.admin.audit.AdminAuditRepository;
import com.beentteum.admin.report.service.AdminReportService;
import com.beentteum.admin.user.AdminUserRepository;
import com.beentteum.admin.validation.AdminCafeAccessValidator;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import com.beentteum.common.security.JwtTokenProvider;
import com.beentteum.common.security.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** JWT 가 유효해도 DB 의 계정 상태가 관리자가 아니면 조회 API 가 데이터를 읽기 전에 거절한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminReadApiAccessTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtTokenProvider tokens;

    // audit-logs, users 컨트롤러는 readOnly 트랜잭션을 열기 때문에, DB 없이 돌리려고 막는다
    @MockitoBean(name = "transactionManager")
    PlatformTransactionManager transactionManager;

    @MockitoBean
    AdminCafeAccessValidator validator;

    @MockitoBean
    AdminReportService reports;

    @MockitoBean
    AdminAnalysisService analysis;

    @MockitoBean
    AdminAuditRepository audit;

    @MockitoBean
    AdminUserRepository users;

    @Test
    void inactiveAdminIsRejectedOnEveryReadApi() throws Exception {
        doThrow(new BusinessException(ErrorCode.ACCESS_DENIED, "비활성화된 계정은 접근할 수 없습니다."))
                .when(validator).validateAdmin("1");
        String auth = "Bearer " + tokens.createAccessToken("1", Role.ADMIN);

        for (String path : new String[] {"/api/admin/reports", "/api/admin/reports/1",
                "/api/admin/analysis/cafes", "/api/admin/analysis/cafes/1",
                "/api/admin/audit-logs", "/api/admin/users"}) {
            mvc.perform(get(path).header("Authorization", auth))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        }
        verifyNoInteractions(reports, analysis, audit, users);
    }
}
