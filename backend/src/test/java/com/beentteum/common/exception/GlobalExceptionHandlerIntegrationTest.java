
package com.beentteum.common.exception;

import com.beentteum.common.security.JwtTokenProvider;
import com.beentteum.common.security.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GlobalExceptionHandlerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    // 인증된 요청에서 존재하지 않는 API는 500이 아닌 404를 반환해야 한다.
    @Test
    void 존재하지_않는_API는_404를_반환한다() throws Exception {
        String token = jwtTokenProvider.createAccessToken("1", Role.USER);
        mockMvc.perform(get("/api/auth/nothing").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }
}
