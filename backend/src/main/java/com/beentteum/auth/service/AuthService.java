package com.beentteum.auth.service;

import com.beentteum.auth.dto.AuthResponse;
import com.beentteum.auth.dto.AvailabilityResponse;
import com.beentteum.auth.dto.ConsentRequest;
import com.beentteum.auth.dto.LoginRequest;
import com.beentteum.auth.dto.SignupRequest;
import com.beentteum.auth.dto.UserResponse;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import com.beentteum.common.security.JwtProperties;
import com.beentteum.common.security.JwtTokenProvider;
import com.beentteum.common.security.Role;
import com.beentteum.user.entity.User;
import com.beentteum.user.entity.UserTermsConsent;
import com.beentteum.user.repository.UserRepository;
import com.beentteum.user.repository.UserTermsConsentRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String TERMS_VERSION = "1.0";
    private static final Set<String> REQUIRED_CONSENTS = Set.of("age", "service", "privacy", "location");
    private static final Set<String> ALL_CONSENTS = Set.of(
            "age", "service", "privacy", "location", "marketing", "notification", "thirdParty", "push", "sms"
    );
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final UserRepository userRepository;
    private final UserTermsConsentRepository consentRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final JwtProperties jwtProperties;

    public AuthService(
            UserRepository userRepository,
            UserTermsConsentRepository consentRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            JwtProperties jwtProperties
    ) {
        this.userRepository = userRepository;
        this.consentRepository = consentRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public UserResponse signup(SignupRequest request) {
        String email = normalizeEmail(request.email());
        String nickname = request.nickname().strip();

        validateConsents(request.consents());
        if (userRepository.existsByEmailIgnoreCase(email)
                || userRepository.existsByNicknameIgnoreCase(nickname)) {
            throw new BusinessException(ErrorCode.RESOURCE_CONFLICT);
        }

        User user = new User(
                email,
                passwordEncoder.encode(request.password()),
                Role.USER,
                nickname,
                request.phoneNumber().replaceAll("\\D", "")
        );

        User savedUser;
        try {
            savedUser = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessException(ErrorCode.RESOURCE_CONFLICT);
        }

        User registeredUser = savedUser;
        List<UserTermsConsent> consents = request.consents().stream()
                .map(consent -> new UserTermsConsent(
                        registeredUser,
                        consent.code(),
                        consent.version(),
                        consent.accepted()
                ))
                .toList();
        consentRepository.saveAll(consents);
        return toUserResponse(savedUser);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request, boolean adminOnly) {
        String email = normalizeEmail(request.email());
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> invalidCredentials());

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw invalidCredentials();
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED);
        }
        if (adminOnly && user.getRole() != Role.ADMIN) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED);
        }

        String token = jwtTokenProvider.createAccessToken(user.getUserId().toString(), user.getRole());
        return new AuthResponse(
                token,
                "Bearer",
                jwtProperties.accessTokenExpiration().toSeconds(),
                toUserResponse(user)
        );
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(String principal) {
        long userId;
        try {
            userId = Long.parseLong(principal);
        } catch (NumberFormatException exception) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }

        User user = userRepository.findById(userId)
                .filter(account -> "ACTIVE".equals(account.getStatus()))
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        return toUserResponse(user);
    }

    @Transactional(readOnly = true)
    public AvailabilityResponse emailAvailability(String email) {
        validateEmail(email);
        return new AvailabilityResponse(!userRepository.existsByEmailIgnoreCase(normalizeEmail(email)));
    }

    @Transactional(readOnly = true)
    public AvailabilityResponse nicknameAvailability(String nickname) {
        if (nickname == null || !nickname.matches("^[가-힣a-zA-Z]{2,10}$")) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
        return new AvailabilityResponse(!userRepository.existsByNicknameIgnoreCase(nickname.strip()));
    }

    private void validateConsents(List<ConsentRequest> consents) {
        if (consents == null || consents.size() != ALL_CONSENTS.size()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }

        Set<String> seen = new HashSet<>();
        for (ConsentRequest consent : consents) {
            if (consent == null
                    || consent.accepted() == null
                    || !ALL_CONSENTS.contains(consent.code())
                    || !TERMS_VERSION.equals(consent.version())
                    || !seen.add(consent.code())) {
                throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
            }
        }

        boolean hasAllRequired = consents.stream()
                .filter(consent -> REQUIRED_CONSENTS.contains(consent.code()))
                .allMatch(consent -> Boolean.TRUE.equals(consent.accepted()));
        if (!hasAllRequired || !seen.containsAll(ALL_CONSENTS)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
    }

    private void validateEmail(String email) {
        if (email == null || email.length() > 255 || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
    }

    private BusinessException invalidCredentials() {
        return new BusinessException(ErrorCode.UNAUTHORIZED, "이메일 또는 비밀번호를 확인해 주세요.");
    }

    private String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private UserResponse toUserResponse(User user) {
        return new UserResponse(
                user.getUserId(),
                user.getEmail(),
                user.getNickname(),
                user.getRole().name()
        );
    }
}
