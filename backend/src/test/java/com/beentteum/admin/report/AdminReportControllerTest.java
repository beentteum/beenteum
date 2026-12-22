package com.beentteum.admin.report;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.beentteum.admin.report.service.AdminReportService;
import com.beentteum.common.security.JwtTokenProvider;
import com.beentteum.common.security.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminReportControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtTokenProvider tokens;

    @MockitoBean
    AdminReportService service;

    @Test
    void noTokenIsUnauthorized() throws Exception {
        mvc.perform(get("/api/admin/reports"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(service);
    }

    @Test
    void userRoleIsForbidden() throws Exception {
        mvc.perform(patch("/api/admin/reports/1/status")
                        .header("Authorization", "Bearer " + tokens.createAccessToken("2", Role.USER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VALID\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verifyNoInteractions(service);
    }

    @Test
    void unknownStatusIsBadRequest() throws Exception {
        mvc.perform(patch("/api/admin/reports/1/status")
                        .header("Authorization", admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DELETED\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void invalidPageSizeIsBadRequest() throws Exception {
        mvc.perform(get("/api/admin/reports").param("size", "101").header("Authorization", admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"));
        verifyNoInteractions(service);
    }

    private String admin() {
        return "Bearer " + tokens.createAccessToken("1", Role.ADMIN);
    }
}
