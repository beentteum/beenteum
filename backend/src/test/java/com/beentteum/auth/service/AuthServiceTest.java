package com.beentteum.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.beentteum.auth.dto.ConsentRequest;
import com.beentteum.auth.dto.LoginRequest;
import com.beentteum.auth.dto.SignupRequest;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import com.beentteum.common.security.JwtProperties;
import com.beentteum.common.security.JwtTokenProvider;
import com.beentteum.common.security.Role;
import com.beentteum.user.entity.User;
import com.beentteum.user.repository.UserRepository;
import com.beentteum.user.repository.UserTermsConsentRepository;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class AuthServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserTermsConsentRepository consentRepository = mock(UserTermsConsentRepository.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final JwtProperties jwtProperties = new JwtProperties(
            "dGVzdC1vbmx5LXNlY3JldC1rZXktZm9yLXVuaXQtdGVzdHMtMTIzNA==",
            Duration.ofMinutes(30)
    );
    private final JwtTokenProvider jwtTokenProvider = new JwtTokenProvider(jwtProperties);
    private final AuthService service = new AuthService(
            userRepository,
            consentRepository,
            passwordEncoder,
            jwtTokenProvider,
            jwtProperties
    );

    @BeforeEach
    void stubUserInsert() {
        when(userRepository.saveAndFlush(any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void signupHashesPasswordAssignsUserRoleAndStoresConsentRows() {
        SignupRequest request = signupRequest(validConsents());

        var result = service.signup(request);

        assertThat(result.email()).isEqualTo("person@example.com");
        assertThat(result.role()).isEqualTo("USER");
        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        assertThat(userCaptor.getValue().getPasswordHash()).isNotEqualTo(request.password());
        assertThat(passwordEncoder.matches(request.password(), userCaptor.getValue().getPasswordHash())).isTrue();
        assertThat(userCaptor.getValue().getNickname()).isEqualTo("닉네임");
        assertThat(userCaptor.getValue().getPhoneNumber()).isEqualTo("01012345678");
        verify(consentRepository).saveAll(org.mockito.ArgumentMatchers.argThat(
                rows -> rows.spliterator().getExactSizeIfKnown() == 9
        ));
    }

    @Test
    void signupRejectsMissingRequiredConsentBeforeSaving() {
        List<ConsentRequest> consents = validConsents().stream()
                .map(consent -> consent.code().equals("privacy")
                        ? new ConsentRequest(consent.code(), consent.version(), false)
                        : consent)
                .toList();

        assertThatThrownBy(() -> service.signup(signupRequest(consents)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_INPUT_VALUE);
        verifyNoInteractions(userRepository, consentRepository);
    }

    @Test
    void signupRejectsExistingEmail() {
        when(userRepository.existsByEmailIgnoreCase("person@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.signup(signupRequest(validConsents())))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_CONFLICT);
        verify(userRepository, org.mockito.Mockito.never()).saveAndFlush(any(User.class));
    }

    @Test
    void loginIssuesJwtAfterPasswordVerification() {
        User user = user("person@example.com", Role.USER, "ValidPass1!");
        ReflectionTestUtils.setField(user, "userId", 42L);
        when(userRepository.findByEmailIgnoreCase("person@example.com")).thenReturn(Optional.of(user));

        var result = service.login(new LoginRequest("person@example.com", "ValidPass1!"), false);

        assertThat(jwtTokenProvider.getAuthentication(result.accessToken()).getName()).isEqualTo("42");
        assertThat(result.user().role()).isEqualTo("USER");
        assertThat(result.expiresIn()).isEqualTo(1800);
    }

    @Test
    void loginRejectsWrongPasswordAndAdminLoginRejectsUserRole() {
        User user = user("person@example.com", Role.USER, "ValidPass1!");
        ReflectionTestUtils.setField(user, "userId", 42L);
        when(userRepository.findByEmailIgnoreCase("person@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.login(new LoginRequest("person@example.com", "WrongPass1!"), false))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNAUTHORIZED);
        assertThatThrownBy(() -> service.login(new LoginRequest("person@example.com", "ValidPass1!"), true))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ACCESS_DENIED);
    }

    private User user(String email, Role role, String password) {
        return new User(email, passwordEncoder.encode(password), role, "닉네임", "01012345678");
    }

    private SignupRequest signupRequest(List<ConsentRequest> consents) {
        return new SignupRequest(
                "Person@Example.com",
                "ValidPass1!",
                "닉네임",
                "010-1234-5678",
                consents
        );
    }

    private List<ConsentRequest> validConsents() {
        return List.of(
                new ConsentRequest("age", "1.0", true),
                new ConsentRequest("service", "1.0", true),
                new ConsentRequest("privacy", "1.0", true),
                new ConsentRequest("location", "1.0", true),
                new ConsentRequest("marketing", "1.0", false),
                new ConsentRequest("notification", "1.0", false),
                new ConsentRequest("thirdParty", "1.0", false),
                new ConsentRequest("push", "1.0", false),
                new ConsentRequest("sms", "1.0", false)
        );
    }
}
