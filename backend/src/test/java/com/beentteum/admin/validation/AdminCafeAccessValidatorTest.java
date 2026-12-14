
package com.beentteum.admin.validation;

import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import com.beentteum.common.security.Role;
import com.beentteum.user.entity.User;
import com.beentteum.user.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminCafeAccessValidatorTest {

    private final UserRepository userRepository =
            mock(UserRepository.class);

    private final AdminCafeAccessValidator validator =
            new AdminCafeAccessValidator(userRepository);

    @Test
    @DisplayName("활성 관리자는 접근할 수 있다")
    void activeAdmin() {
        User user = mock(User.class);

        when(user.getStatus()).thenReturn("ACTIVE");
        when(user.getRole()).thenReturn(Role.ADMIN);
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(user));

        assertEquals(
                Long.valueOf(1L),
                validator.validateAdmin("1")
        );

        verify(userRepository).findById(1L);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    @DisplayName("인증 사용자 ID가 없으면 접근을 차단한다")
    void missingUserId(String userId) {
        assertError(
                ErrorCode.UNAUTHORIZED,
                () -> validator.validateAdmin(userId)
        );

        verifyNoInteractions(userRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "abc",
            "1.5",
            "0",
            "-1",
            "9223372036854775808"
    })
    @DisplayName("잘못된 사용자 ID는 접근을 차단한다")
    void invalidUserId(String userId) {
        assertError(
                ErrorCode.INVALID_TOKEN,
                () -> validator.validateAdmin(userId)
        );

        verifyNoInteractions(userRepository);
    }

    @Test
    @DisplayName("존재하지 않는 사용자는 접근할 수 없다")
    void userNotFound() {
        when(userRepository.findById(1L))
                .thenReturn(Optional.empty());

        assertError(
                ErrorCode.UNAUTHORIZED,
                () -> validator.validateAdmin("1")
        );
    }

    @Test
    @DisplayName("비활성 관리자는 접근할 수 없다")
    void inactiveAdmin() {
        User user = mock(User.class);

        when(user.getStatus()).thenReturn("INACTIVE");
        when(user.getRole()).thenReturn(Role.ADMIN);
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(user));

        assertError(
                ErrorCode.ACCESS_DENIED,
                () -> validator.validateAdmin("1")
        );
    }

    @Test
    @DisplayName("일반 사용자는 관리자 기능에 접근할 수 없다")
    void normalUser() {
        User user = mock(User.class);

        when(user.getStatus()).thenReturn("ACTIVE");
        when(user.getRole()).thenReturn(Role.USER);
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(user));

        assertError(
                ErrorCode.ACCESS_DENIED,
                () -> validator.validateAdmin("1")
        );
    }

    @Test
    @DisplayName("상태 정보가 없는 사용자는 접근할 수 없다")
    void missingStatus() {
        User user = mock(User.class);

        when(user.getStatus()).thenReturn(null);
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(user));

        assertError(
                ErrorCode.ACCESS_DENIED,
                () -> validator.validateAdmin("1")
        );
    }

    @Test
    @DisplayName("역할 정보가 없는 사용자는 접근할 수 없다")
    void missingRole() {
        User user = mock(User.class);

        when(user.getStatus()).thenReturn("ACTIVE");
        when(user.getRole()).thenReturn(null);
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(user));

        assertError(
                ErrorCode.ACCESS_DENIED,
                () -> validator.validateAdmin("1")
        );
    }

    private void assertError(
            ErrorCode expected,
            Runnable action
    ) {
        BusinessException exception = assertThrows(
                BusinessException.class,
                action::run
        );

        assertEquals(
                expected,
                exception.getErrorCode()
        );
    }
}
