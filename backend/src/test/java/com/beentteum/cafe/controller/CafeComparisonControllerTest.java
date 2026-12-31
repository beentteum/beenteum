package com.beentteum.cafe.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import com.beentteum.cafe.dto.CafeComparisonResponse.Item;
import com.beentteum.cafe.repository.CafeComparisonRepository;
import com.beentteum.cafe.repository.CafeSearchRepository;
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
class CafeComparisonControllerTest {

    private static final String PATH = "/api/cafes/comparison";

    @Autowired MockMvc mvc;
    @MockitoBean CafeComparisonRepository repository;
    @MockitoBean CafeSearchRepository searchRepository;

    @Test
    void repeatedQueryParametersArePublicAndPreserveOrderAndNulls() throws Exception {
        when(repository.findActiveCafes(List.of(205L, 101L), 37.5, 127.03))
                .thenReturn(List.of(item("101"), item("205")));

        mvc.perform(get(PATH + "?cafeIds=205&cafeIds=101&originLat=37.50&originLng=127.03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.data.items[0].cafeId").value("205"))
                .andExpect(jsonPath("$.data.items[0].cafeId").isString())
                .andExpect(jsonPath("$.data.items[1].cafeId").value("101"))
                .andExpect(jsonPath("$.data.items[0].wifiAvailable").value(false))
                .andExpect(jsonPath("$.data.items[0].outletAvailable").hasJsonPath())
                .andExpect(jsonPath("$.data.items[0].outletAvailable").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].imageUrl").hasJsonPath())
                .andExpect(jsonPath("$.data.items[0].imageUrl").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].currentCongestion").hasJsonPath())
                .andExpect(jsonPath("$.data.items[0].currentCongestion").doesNotExist());
    }

    @Test
    void missingEmptyAndCommaSeparatedIdsAreRejected() throws Exception {
        for (String query : List.of("", "?cafeIds=205&cafeIds=&cafeIds=101", "?cafeIds=205,101",
                "?cafeIds=205&cafeIds=101,102", "?cafeIds=205&cafeIds=abc")) {
            mvc.perform(get(PATH + query))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"));
        }
        verifyNoInteractions(repository);
    }

    @Test
    void missingCafeUsesCommonNotFoundResponse() throws Exception {
        when(repository.findActiveCafes(List.of(205L, 101L), null, null)).thenReturn(List.of(item("205")));
        mvc.perform(get(PATH).queryParam("cafeIds", "205", "101"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void existingSearchStaysPublicAndOtherComparisonRequestsStayProtected() throws Exception {
        when(searchRepository.findActiveCafes(any(), any())).thenReturn(List.of());
        mvc.perform(get("/api/cafes")).andExpect(status().isOk());
        mvc.perform(post(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH + "/205")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/cafes")).andExpect(status().isUnauthorized());
    }

    @Test
    void serializesV4FieldsAndPreservesEmptyPurposesZeroSeatsAndNullCongestion() throws Exception {
        var enriched = new Item("205", "Cafe", null, null, null, "/uploads/cafes/205/main.jpg", null,
                true, false, null, "TABLE", 12, null, null, "서울특별시", "마포구", List.of(),
                "OPEN", "NONE", 0, 4, null, null);
        when(repository.findActiveCafes(List.of(205L, 101L), null, null))
                .thenReturn(List.of(item("101"), enriched));
        mvc.perform(get(PATH).queryParam("cafeIds", "205", "101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].cafeId").value("205"))
                .andExpect(jsonPath("$.data.items[0].imageUrl").value("/uploads/cafes/205/main.jpg"))
                .andExpect(jsonPath("$.data.items[0].sido").value("서울특별시"))
                .andExpect(jsonPath("$.data.items[0].sigungu").value("마포구"))
                .andExpect(jsonPath("$.data.items[0].wifiType").value("OPEN"))
                .andExpect(jsonPath("$.data.items[0].outletType").value("NONE"))
                .andExpect(jsonPath("$.data.items[0].visitPurposes").isArray())
                .andExpect(jsonPath("$.data.items[0].visitPurposes").isEmpty())
                .andExpect(jsonPath("$.data.items[0].singleSeatCount").value(0))
                .andExpect(jsonPath("$.data.items[0].doubleSeatCount").value(4))
                .andExpect(jsonPath("$.data.items[0].fourSeatCount").hasJsonPath())
                .andExpect(jsonPath("$.data.items[0].fourSeatCount").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].groupSeatCount").hasJsonPath())
                .andExpect(jsonPath("$.data.items[0].groupSeatCount").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].currentCongestion").hasJsonPath())
                .andExpect(jsonPath("$.data.items[0].currentCongestion").doesNotExist())
                .andExpect(jsonPath("$.data.items[1].visitPurposes").hasJsonPath())
                .andExpect(jsonPath("$.data.items[1].visitPurposes").doesNotExist());
    }

    private Item item(String id) {
        return new Item(id, "Cafe", null, null, null, null, null, false, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null);
    }
}
