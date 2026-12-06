package com.beentteum.fieldauth.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Optional;

import com.beentteum.common.security.JwtTokenProvider;
import com.beentteum.common.security.Role;
import com.beentteum.fieldauth.repository.FieldAuthRepository;
import com.beentteum.fieldauth.repository.FieldAuthRepository.QrTarget;
import com.beentteum.fieldauth.repository.FieldAuthRepository.SessionRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FieldAuthControllerTest {

    private static final String PATH = "/api/field-auth/sessions";
    private static final String BODY = """
            {"qrToken":"qr-abc","latitude":37.54,"longitude":127.05}
            """;

    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider jwtTokenProvider;
    @MockitoBean FieldAuthRepository repository;
    // 테스트는 DB 에 접속하지 않으므로 트랜잭션 관리자도 Mock 으로 대체 (getTransaction → null, commit/rollback no-op)
    @MockitoBean PlatformTransactionManager transactionManager;

    @BeforeEach
    void activeUser() {
        when(repository.lockUserAndFindStatus(7L)).thenReturn(Optional.of("ACTIVE"));
        when(repository.findUserStatus(7L)).thenReturn(Optional.of("ACTIVE"));
    }

    @Test
    void 로그인하지_않으면_401() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get(PATH + "/current?cafeId=10"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(repository);
    }

    @Test
    void 인증_성공시_201과_visitToken을_반환한다() throws Exception {
        when(repository.findQrTarget("qr-abc", 37.54, 127.05))
                .thenReturn(Optional.of(new QrTarget(10L, "빈틈카페", "ACTIVE", "ACTIVE", 30.0)));
        when(repository.findLatestReportAt(7L, 10L)).thenReturn(Optional.empty());
        when(repository.insertSession(eq(7L), eq(10L), eq("빈틈카페"), any(Instant.class)))
                .thenAnswer(call -> new SessionRow(55L, 7L, 10L, "빈틈카페", "ACTIVE", "ACTIVE", call.getArgument(3), false));

        mvc.perform(post(PATH).header("Authorization", bearer("7"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("현장 인증이 완료되었습니다."))
                .andExpect(jsonPath("$.data.visitToken").value("55"))
                .andExpect(jsonPath("$.data.cafeId").value("10"))
                .andExpect(jsonPath("$.data.cafeName").value("빈틈카페"))
                .andExpect(jsonPath("$.data.distanceMeters").value(30))
                .andExpect(jsonPath("$.data.remainingSeconds").value(900))
                .andExpect(jsonPath("$.data.expiresAt").isString());
    }

    @Test
    void 잘못된_입력은_400_INVALID_INPUT_VALUE() throws Exception {
        for (String body : new String[] {
                "{\"qrToken\":\"\",\"latitude\":37.5,\"longitude\":127.0}",
                "{\"qrToken\":\"qr\",\"latitude\":91,\"longitude\":127.0}",
                "{\"qrToken\":\"qr\",\"latitude\":37.5}"}) {
            mvc.perform(post(PATH).header("Authorization", bearer("7"))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"));
        }
        verifyNoInteractions(repository);
    }

    @Test
    void 반경_밖이면_403_LOCATION_OUT_OF_RANGE() throws Exception {
        when(repository.findQrTarget(anyString(), anyDouble(), anyDouble()))
                .thenReturn(Optional.of(new QrTarget(10L, "c", "ACTIVE", "ACTIVE", 350.0)));

        mvc.perform(post(PATH).header("Authorization", bearer("7"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("LOCATION_OUT_OF_RANGE"));
    }

    @Test
    void 없는_QR은_400_INVALID_QR_CODE() throws Exception {
        when(repository.findQrTarget(anyString(), anyDouble(), anyDouble())).thenReturn(Optional.empty());

        mvc.perform(post(PATH).header("Authorization", bearer("7"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QR_CODE"));
    }

    @Test
    void 비활성_회원은_401() throws Exception {
        when(repository.lockUserAndFindStatus(7L)).thenReturn(Optional.of("INACTIVE"));
        when(repository.findUserStatus(7L)).thenReturn(Optional.empty());

        mvc.perform(post(PATH).header("Authorization", bearer("7"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get(PATH + "/current?cafeId=10").header("Authorization", bearer("7")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 현재_인증이_없으면_data는_null() throws Exception {
        when(repository.findLatestUnusedActiveSession(anyLong(), anyLong())).thenReturn(Optional.empty());

        mvc.perform(get(PATH + "/current?cafeId=10").header("Authorization", bearer("7")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    private String bearer(String userId) {
        return "Bearer " + jwtTokenProvider.createAccessToken(userId, Role.USER);
    }
}
