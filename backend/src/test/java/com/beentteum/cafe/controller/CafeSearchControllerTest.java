package com.beentteum.cafe.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import com.beentteum.admin.model.CafeOutletType;
import com.beentteum.admin.model.CafeVisitPurpose;
import com.beentteum.admin.model.CafeWifiType;
import com.beentteum.cafe.dto.CafeDetailResponse;
import com.beentteum.cafe.dto.CafeSearchFilters;
import com.beentteum.cafe.dto.CafeSearchResponse;
import com.beentteum.cafe.repository.CafeSearchRepository;
import com.beentteum.cafe.service.CafeDetailService;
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
class CafeSearchControllerTest {

    @Autowired MockMvc mvc;

    @MockitoBean CafeSearchRepository repository;
    @MockitoBean CafeDetailService cafeDetailService;

    @Test
    void publicGetUsesCommonResponseAndSerializesIdAsString() throws Exception {
        when(repository.findActiveCafes(any(), any())).thenReturn(List.of(new CafeSearchResponse.Item(
                "9007199254740993", "Cafe", null, null, null, null, null, null, null, null,
                null, null, null, null, null, null)));

        mvc.perform(get("/api/cafes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.data.items[0].cafeId").isString())
                .andExpect(jsonPath("$.data.items[0].cafeId").value("9007199254740993"))
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.items[0].imageUrl").hasJsonPath())
                .andExpect(jsonPath("$.data.items[0].imageUrl").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].visitPurposes").hasJsonPath())
                .andExpect(jsonPath("$.data.items[0].visitPurposes").doesNotExist());
        verify(repository).findActiveCafes(any(), eq(CafeSearchFilters.NONE));
    }

    @Test
    void bindsNewRawFiltersAndSerializesV4Fields() throws Exception {
        when(repository.findActiveCafes(any(), any())).thenReturn(List.of(new CafeSearchResponse.Item(
                "1", "Cafe", null, null, null, true, false, null, null, null,
                "/uploads/cafes/1/main.jpg", "서울특별시", "마포구", List.of("STUDY", "WORK"), "OPEN", "NONE")));

        mvc.perform(get("/api/cafes").param("sido", " 서울특별시 ").param("sigungu", " 마포구 ")
                        .param("visitPurposes", "STUDY", "WORK").param("wifiType", "OPEN")
                        .param("outletType", "NONE").param("wifi", "true").param("outlet", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].imageUrl").value("/uploads/cafes/1/main.jpg"))
                .andExpect(jsonPath("$.data.items[0].sido").value("서울특별시"))
                .andExpect(jsonPath("$.data.items[0].sigungu").value("마포구"))
                .andExpect(jsonPath("$.data.items[0].visitPurposes[1]").value("WORK"))
                .andExpect(jsonPath("$.data.items[0].wifiType").value("OPEN"))
                .andExpect(jsonPath("$.data.items[0].outletType").value("NONE"));
        verify(repository).findActiveCafes(any(), eq(new CafeSearchFilters("서울특별시", "마포구",
                List.of(CafeVisitPurpose.STUDY, CafeVisitPurpose.WORK), CafeWifiType.OPEN, CafeOutletType.NONE)));
    }

    @Test
    void acceptsCityAndSinglePurposeWithoutDistrict() throws Exception {
        when(repository.findActiveCafes(any(), any())).thenReturn(List.of());
        mvc.perform(get("/api/cafes").param("sido", "서울특별시").param("visitPurposes", "REST"))
                .andExpect(status().isOk());
        verify(repository).findActiveCafes(any(), eq(new CafeSearchFilters("서울특별시", null,
                List.of(CafeVisitPurpose.REST), null, null)));
    }

    @Test
    void rejectsInvalidV4FiltersBeforeRepositoryAccess() throws Exception {
        for (var params : List.of(
                Map.of("sigungu", List.of("마포구")),
                Map.of("sido", List.of("서울")),
                Map.of("sido", List.of("경기도")),
                Map.of("sido", List.of(" ")),
                Map.of("sido", List.of("서울특별시"), "sigungu", List.of("가상구")),
                Map.of("sido", List.of("서울특별시"), "sigungu", List.of(" ")),
                Map.of("sido", List.of("서울특별시", "서울특별시")),
                Map.of("sido", List.of("서울특별시"), "sigungu", List.of("마포구", "마포구")),
                Map.of("visitPurposes", List.of("")),
                Map.of("visitPurposes", List.of("STUDY,WORK")),
                Map.of("visitPurposes", List.of("STUDY", "WORK,REST")),
                Map.of("visitPurposes", List.of("STUDY", "STUDY")),
                Map.of("visitPurposes", List.of("STUDY", "WORK", "CONVERSATION", "REST", "WORK")),
                Map.of("visitPurposes", List.of("study")),
                Map.of("visitPurposes", List.of("OTHER")),
                Map.of("wifiType", List.of("OPEN", "NONE")),
                Map.of("wifiType", List.of("")),
                Map.of("wifiType", List.of("open")),
                Map.of("wifiType", List.of("PUBLIC")),
                Map.of("outletType", List.of("")),
                Map.of("outletType", List.of("ALL", "NONE")),
                Map.of("outletType", List.of("SOME")),
                Map.of("wifi", List.of("false"), "wifiType", List.of("PASSWORD_REQUIRED")),
                Map.of("outlet", List.of("true"), "outletType", List.of("NONE")))) {
            var request = get("/api/cafes");
            params.forEach((name, values) -> request.param(name, values.toArray(String[]::new)));
            mvc.perform(request).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"));
        }
        verifyNoInteractions(repository);
    }

    @Test
    void keywordWithNullCharacterIsRejectedBeforeDatabaseAccess() throws Exception {
        mvc.perform(get("/api/cafes").param("q", "카페\0검색"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"));

        verifyNoInteractions(repository);
    }

    @Test
    void otherMethodsStillRequireAuthenticationAndCafeDetailIsPublic() throws Exception {
        when(cafeDetailService.getCafeDetail(1L)).thenReturn(new CafeDetailResponse(
                1L, "Test Cafe", "Addr", "Road", 37.5, 127.0,
                "11000", "20000", "ACTIVE", null, null));

        mvc.perform(post("/api/cafes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/cafes/1")).andExpect(status().isOk());
    }

    @Test
    void invalidBindingAndInvalidCoordinatePairsUseTheCommonErrorCode() throws Exception {
        mvc.perform(get("/api/cafes").param("page", "invalid").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"));
        mvc.perform(get("/api/cafes").param("sort", "DISTANCE_ASC").param("originLat", "37"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"));
    }
}