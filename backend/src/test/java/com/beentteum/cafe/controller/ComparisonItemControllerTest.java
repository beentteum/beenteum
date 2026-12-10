package com.beentteum.cafe.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.beentteum.cafe.dto.ComparisonItemResponse.Item;
import com.beentteum.cafe.repository.ComparisonItemRepository;
import com.beentteum.cafe.repository.ComparisonItemRepository.ListRow;
import com.beentteum.cafe.repository.ComparisonItemRepository.LockedCafe;
import com.beentteum.cafe.repository.ComparisonItemRepository.StoredItem;
import com.beentteum.common.security.JwtProperties;
import com.beentteum.common.security.JwtTokenProvider;
import com.beentteum.common.security.Role;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ComparisonItemControllerTest {
    private static final String PATH = "/api/comparison/items";

    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider jwt;
    @Autowired JwtProperties jwtProperties;
    @MockitoBean ComparisonItemRepository repository;
    @MockitoBean PlatformTransactionManager transactionManager;

    @BeforeEach
    void stubTransactionsForMvcWithoutDatabase() {
        when(transactionManager.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
    }

    @Test
    void authenticatedRolesReadTheirOwnOrderedList() throws Exception {
        when(repository.findList(1L)).thenReturn(Optional.of(new ListRow("ACTIVE",
                List.of(new Item("205", "B"), new Item("101", "A")))));
        when(repository.findList(2L)).thenReturn(Optional.of(new ListRow("ACTIVE", List.of())));
        mvc.perform(get(PATH).param("userId", "2").header("Authorization", bearer("1", Role.USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.data.items[0].cafeId").isString())
                .andExpect(jsonPath("$.data.items[0].cafeId").value("205"))
                .andExpect(jsonPath("$.data.items[1].cafeId").value("101"))
                .andExpect(jsonPath("$.data.count").value(2))
                .andExpect(jsonPath("$.data.maxCount").value(3))
                .andExpect(jsonPath("$.data.canCompare").value(true));
        mvc.perform(get(PATH).header("Authorization", bearer("2", Role.ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isArray())
                .andExpect(jsonPath("$.data.items").isEmpty())
                .andExpect(jsonPath("$.data.count").value(0))
                .andExpect(jsonPath("$.data.canCompare").value(false));
        verify(repository).findList(1L);
        verify(repository).findList(2L);
    }

    @Test
    void writesReturn200AndUsePrincipalOnly() throws Exception {
        when(repository.lockUser(1L)).thenReturn(Optional.of("ACTIVE"));
        when(repository.lockCafes(any())).thenReturn(List.of(new LockedCafe(101L, "ACTIVE")));
        when(repository.findList(1L)).thenReturn(Optional.of(new ListRow("ACTIVE", List.of())));
        String token = bearer("1", Role.ADMIN);
        mvc.perform(put(PATH + "/0101").param("userId", "2").header("Authorization", token))
                .andExpect(status().isOk());
        verify(repository).insert(1L, 101L, 1);
        when(repository.findStored(1L)).thenReturn(List.of(new StoredItem(101L, 1)));
        mvc.perform(put(PATH + "/101").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(delete(PATH + "/101").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(delete(PATH + "/999").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(delete(PATH).header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isEmpty());
        mvc.perform(delete(PATH).header("Authorization", token)).andExpect(status().isOk());
        verify(repository).delete(1L, 101L);
        verify(repository).delete(1L, 999L);
    }

    @Test
    void rejectsAuthenticationFailuresAndInvalidIdsBeforeRepository() throws Exception {
        problem(mvc.perform(get(PATH)), 401, "UNAUTHORIZED");
        problem(mvc.perform(get(PATH).header("Authorization", "Bearer invalid")), 401, "INVALID_TOKEN");
        var expired = new JwtTokenProvider(new JwtProperties(jwtProperties.secret(), Duration.ofSeconds(-1)));
        problem(mvc.perform(get(PATH).header("Authorization",
                "Bearer " + expired.createAccessToken("1", Role.USER))), 401, "EXPIRED_TOKEN");
        problem(mvc.perform(get(PATH).header("Authorization", bearer("email@example.com", Role.USER))),
                401, "UNAUTHORIZED");
        for (String id : List.of("abc", "0", "-1", "+1", "1.5", " 1", "9223372036854775808")) {
            problem(mvc.perform(put(PATH + "/{id}", id).header("Authorization", bearer("1", Role.USER))),
                    400, "INVALID_INPUT_VALUE");
            problem(mvc.perform(delete(PATH + "/{id}", id).header("Authorization", bearer("1", Role.USER))),
                    400, "INVALID_INPUT_VALUE");
        }
        verifyNoInteractions(repository);
    }

    @Test
    void preservesCommonBusinessErrorContract() throws Exception {
        when(repository.findList(1L)).thenReturn(Optional.empty());
        when(repository.findList(2L)).thenReturn(Optional.of(new ListRow("INACTIVE", List.of())));
        problem(mvc.perform(get(PATH).header("Authorization", bearer("1", Role.USER))), 401, "UNAUTHORIZED");
        problem(mvc.perform(get(PATH).header("Authorization", bearer("2", Role.USER))), 403, "ACCESS_DENIED");
        when(repository.lockUser(1L)).thenReturn(Optional.of("ACTIVE"));
        problem(mvc.perform(put(PATH + "/404").header("Authorization", bearer("1", Role.USER))),
                404, "RESOURCE_NOT_FOUND");
        when(repository.lockCafes(any())).thenReturn(List.of(new LockedCafe(4L, "ACTIVE")));
        when(repository.findStored(1L)).thenReturn(List.of(
                new StoredItem(1L, 1), new StoredItem(2L, 2), new StoredItem(3L, 3)));
        problem(mvc.perform(put(PATH + "/4").header("Authorization", bearer("1", Role.USER))),
                409, "COMPARISON_LIMIT_EXCEEDED");
    }

    private String bearer(String subject, Role role) {
        return "Bearer " + jwt.createAccessToken(subject, role);
    }

    private void problem(ResultActions result, int statusCode, String code) throws Exception {
        result.andExpect(status().is(statusCode))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(statusCode))
                .andExpect(jsonPath("$.code").value(code));
    }
}
