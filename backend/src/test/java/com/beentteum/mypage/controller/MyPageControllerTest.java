package com.beentteum.mypage.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.beentteum.mypage.dto.MyPageResponse;
import com.beentteum.mypage.dto.MyPageResponse.ActivityInsightDto;
import com.beentteum.mypage.dto.MyPageResponse.FavoriteCafeDto;
import com.beentteum.mypage.dto.MyPageResponse.ProfileDto;
import com.beentteum.mypage.dto.MyPageResponse.SummaryDto;
import com.beentteum.mypage.service.MyPageService;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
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
class MyPageControllerTest {

    @Autowired MockMvc mvc;

    @MockitoBean MyPageService myPageService;

    @Test
    void getMyPageRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/mypage"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void getMyPageReturnsDataForAuthenticatedUser() throws Exception {
        OffsetDateTime now = OffsetDateTime.of(2026, 12, 6, 17, 0, 0, 0, ZoneOffset.of("+09:00"));
        MyPageResponse body = new MyPageResponse(
                new ProfileDto(1L, "test@example.com", "USER", "ACTIVE", now),
                new SummaryDto(5L, 4L, 2L, 80.0),
                new ActivityInsightDto(now, "Cafe A", 3L, "ACTIVE"),
                List.of(),
                List.of()
        );

        when(myPageService.resolveUserId(any())).thenReturn(1L);
        when(myPageService.getMyPage(1L)).thenReturn(body);

        mvc.perform(get("/api/mypage").with(user("1").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profile.userId").value(1))
                .andExpect(jsonPath("$.data.profile.email").value("test@example.com"))
                .andExpect(jsonPath("$.data.summary.reportCount").value(5));
    }

    @Test
    void getMyFavoritesReturnsListForAuthenticatedUser() throws Exception {
        OffsetDateTime now = OffsetDateTime.of(2026, 12, 6, 17, 0, 0, 0, ZoneOffset.of("+09:00"));
        List<FavoriteCafeDto> favorites = List.of(
                new FavoriteCafeDto(10L, "Favorite Cafe", "Addr", "Road", "TABLE", "QUIET", "CURRENT", "SPARE", now)
        );

        when(myPageService.resolveUserId(any())).thenReturn(1L);
        when(myPageService.getMyFavorites(1L)).thenReturn(favorites);

        mvc.perform(get("/api/mypage/favorites").with(user("1").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].cafeId").value(10))
                .andExpect(jsonPath("$.data[0].name").value("Favorite Cafe"));
    }
}
