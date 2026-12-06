package com.beentteum.home.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.beentteum.home.dto.HomeSummaryResponse;
import com.beentteum.home.service.HomeSummaryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HomeControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    HomeSummaryService service;

    @Test
    void 비회원도_HOME_요약_API에_접근할_수_있고_응답_필드를_반환한다() throws Exception {
        when(service.getSummary()).thenReturn(
                new HomeSummaryResponse(10L, 8L, 25L)
        );

        mvc.perform(get("/api/home/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.data.activeCafeCount").value(10))
                .andExpect(jsonPath("$.data.spaceInfoCafeCount").value(8))
                .andExpect(jsonPath("$.data.recentValidReportCount").value(25));
    }
}
