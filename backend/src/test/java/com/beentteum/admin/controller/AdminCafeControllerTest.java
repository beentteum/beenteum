package com.beentteum.admin.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.beentteum.admin.dto.*;
import com.beentteum.admin.model.AdminCafeSort;
import com.beentteum.admin.model.CafeRegistrationStatus;
import com.beentteum.admin.service.AdminCafeService;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import com.beentteum.common.security.JwtTokenProvider;
import com.beentteum.common.security.Role;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminCafeControllerTest {
    private static final String PATH = "/api/admin/cafes";
    private static final String USER_ID = "7";
    private static final String BODY = """
            {"name":"Test Cafe","address":"Test Address","location":{"lat":37.5,"lng":127.0}}
            """;

    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider jwtTokenProvider;
    @MockitoBean AdminCafeService service;

    private String bearer(Role role) {
        return "Bearer " + jwtTokenProvider.createAccessToken(USER_ID, role);
    }

    private String admin() {
        return bearer(Role.ADMIN);
    }

    @Test
    void summaryReturnsCommonResponse() throws Exception {
        when(service.getSummary(USER_ID)).thenReturn(new AdminCafeSummaryResponse(3, 1, 1, 1));
        mvc.perform(get(PATH + "/summary").header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.completedCount").value(1))
                .andExpect(jsonPath("$.data.pendingCount").value(1))
                .andExpect(jsonPath("$.data.needsUpdateCount").value(1));
        verify(service).getSummary(USER_ID);
    }

    @Test
    void listDefaultParameters() throws Exception {
        when(service.getCafes(eq(USER_ID), any())).thenReturn(new AdminCafeListResponse(List.of(), 0, 10, 0, 0, false));
        mvc.perform(get(PATH).header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isEmpty())
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(10))
                .andExpect(jsonPath("$.data.hasNext").value(false));
        var captor = ArgumentCaptor.forClass(AdminCafeListQuery.class);
        verify(service).getCafes(eq(USER_ID), captor.capture());
        var query = captor.getValue();
        assertEquals(0, (int) query.page());
        assertEquals(10, (int) query.size());
        assertEquals(AdminCafeSort.CREATED_DESC, query.sort());
        assertEquals("", query.q());
        assertEquals("", query.region());
    }

    @Test
    void listBindsFiltersAndPagination() throws Exception {
        when(service.getCafes(eq(USER_ID), any())).thenReturn(new AdminCafeListResponse(List.of(), 1, 5, 10, 2, false));
        mvc.perform(get(PATH).header("Authorization", admin())
                        .param("q", "Cafe").param("region", "성동구")
                        .param("registrationStatus", "PENDING").param("sort", "NAME_ASC")
                        .param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(10));
        var captor = ArgumentCaptor.forClass(AdminCafeListQuery.class);
        verify(service).getCafes(eq(USER_ID), captor.capture());
        var q = captor.getValue();
        assertEquals("Cafe", q.q());
        assertEquals("성동구", q.region());
        assertEquals(CafeRegistrationStatus.PENDING, q.registrationStatus());
        assertEquals(AdminCafeSort.NAME_ASC, q.sort());
        assertEquals(1, (int) q.page());
        assertEquals(5, (int) q.size());
    }

    @Test
    void detailReturnsStringIdAndEmptyImages() throws Exception {
        long id = 9007199254740993L;
        when(service.getCafeDetail(USER_ID, id)).thenReturn(new AdminCafeDetailResponse(
                Long.toString(id), "Cafe", null, "서울특별시 성동구", null, null, "성동구",
                "서울특별시", "성동구", null,
                null, "ACTIVE", CafeRegistrationStatus.NEEDS_UPDATE, null, List.of(), null, null));
        mvc.perform(get(PATH + "/" + id).header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cafeId").isString())
                .andExpect(jsonPath("$.data.cafeId").value(Long.toString(id)))
                .andExpect(jsonPath("$.data.region").value("성동구"))
                .andExpect(jsonPath("$.data.sido").value("서울특별시"))
                .andExpect(jsonPath("$.data.sigungu").value("성동구"))
                .andExpect(jsonPath("$.data.images").isEmpty());
        verify(service).getCafeDetail(USER_ID, id);
    }

    @Test
    void createReturns201() throws Exception {
        when(service.createCafe(eq(USER_ID), any())).thenReturn(new AdminCafeSaveResponse("10"));
        mvc.perform(post(PATH).header("Authorization", admin()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.cafeId").value("10"));
        var captor = ArgumentCaptor.forClass(JsonNode.class);
        verify(service).createCafe(eq(USER_ID), captor.capture());
        assertEquals("Test Cafe", captor.getValue().get("name").stringValue());
    }

    @Test
    void patchPreservesExplicitNullAndMissingFields() throws Exception {
        when(service.updateCafe(eq(USER_ID), eq(10L), any())).thenReturn(new AdminCafeSaveResponse("10"));
        mvc.perform(patch(PATH + "/10").header("Authorization", admin()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"spaceInfo\":{\"outletType\":null}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cafeId").value("10"));
        var captor = ArgumentCaptor.forClass(JsonNode.class);
        verify(service).updateCafe(eq(USER_ID), eq(10L), captor.capture());
        JsonNode space = captor.getValue().get("spaceInfo");
        assertTrue(space.get("outletType").isNull());
        assertNull(space.get("wifiType"));
    }

    @Test
    void deleteReturnsCommonResponse() throws Exception {
        mvc.perform(delete(PATH + "/10").header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.data").doesNotExist());
        verify(service).deleteCafe(USER_ID, 10L);
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mvc.perform(get(PATH + "/summary")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH + "/10")).andExpect(status().isUnauthorized());
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isUnauthorized());
        mvc.perform(patch(PATH + "/10").contentType(MediaType.APPLICATION_JSON).content("{}" )).andExpect(status().isUnauthorized());
        mvc.perform(delete(PATH + "/10")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void ordinaryUserIsForbidden() throws Exception {
        mvc.perform(get(PATH).header("Authorization", bearer(Role.USER)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mvc.perform(delete(PATH + "/10").header("Authorization", bearer(Role.USER)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void malformedJwtIsRejected() throws Exception {
        mvc.perform(get(PATH).header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void invalidQueryParametersAreRejected() throws Exception {
        for (String[] param : new String[][]{{"page", "-1"}, {"size", "0"}, {"size", "101"}, {"page", "bad"}, {"sort", "BAD"}, {"registrationStatus", "BAD"}}) {
            mvc.perform(get(PATH).header("Authorization", admin()).param(param[0], param[1]))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }

    @Test
    void invalidPathIdIsRejected() throws Exception {
        mvc.perform(get(PATH + "/abc").header("Authorization", admin())).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void malformedJsonIsRejected() throws Exception {
        mvc.perform(post(PATH).header("Authorization", admin()).contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST_BODY"));
        verifyNoInteractions(service);
    }

    @Test
    void businessValidationErrorUsesCommonProblemDetail() throws Exception {
        when(service.createCafe(eq(USER_ID), any())).thenThrow(new BusinessException(ErrorCode.INVALID_INPUT_VALUE));
        mvc.perform(post(PATH).header("Authorization", admin()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"));
    }

    @Test
    void missingCafeReturns404() throws Exception {
        when(service.getCafeDetail(USER_ID, 999L)).thenThrow(new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        mvc.perform(get(PATH + "/999").header("Authorization", admin()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void databaseRoleRejectionReturns403() throws Exception {
        when(service.getSummary(USER_ID)).thenThrow(new BusinessException(ErrorCode.ACCESS_DENIED));
        mvc.perform(get(PATH + "/summary").header("Authorization", admin()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }
}
