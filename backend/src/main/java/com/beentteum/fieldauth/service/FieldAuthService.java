package com.beentteum.fieldauth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import com.beentteum.fieldauth.dto.FieldAuthRequest;
import com.beentteum.fieldauth.dto.FieldAuthResponse;
import com.beentteum.fieldauth.repository.FieldAuthRepository;
import com.beentteum.fieldauth.repository.FieldAuthRepository.SessionRow;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 현장 인증(QR + GPS) 규칙.
 * <ul>
 *   <li>QR 코드가 ACTIVE 이고 카페도 ACTIVE 여야 한다.</li>
 *   <li>현재 위치가 카페 반경 100m 이내여야 한다. 좌표는 저장하지 않는다.</li>
 *   <li>같은 회원이 같은 카페에 마지막으로 제보한 지 60분이 지나지 않았으면 인증하지 않는다.</li>
 *   <li>인증 성공 시 visitToken(세션) 발급. 15분 동안 유효하고, 제보 1회에 사용되면 재사용할 수 없다.</li>
 *   <li>다시 인증하면 같은 카페의 이전 미사용 세션은 REVOKED 된다.</li>
 * </ul>
 */
@Service
public class FieldAuthService {

    public static final double RADIUS_METERS = 100.0;
    public static final Duration SESSION_TTL = Duration.ofMinutes(15);
    public static final Duration REPORT_COOLDOWN = Duration.ofMinutes(60);

    private static final String ACTIVE = "ACTIVE";

    private final FieldAuthRepository repository;
    private final Clock clock;

    @Autowired
    public FieldAuthService(FieldAuthRepository repository) {
        this(repository, Clock.systemUTC());
    }

    public FieldAuthService(FieldAuthRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** QR + 위치 인증. 성공하면 15분짜리 visitToken 을 발급한다. */
    public FieldAuthResponse authenticate(String principal, FieldAuthRequest request) {
        long userId = parseUserId(principal);

        var target = repository.findQrTarget(request.qrToken(), request.latitude(), request.longitude())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_QR_CODE));
        if (!ACTIVE.equals(target.qrStatus()) || !ACTIVE.equals(target.cafeStatus())) {
            throw new BusinessException(ErrorCode.INVALID_QR_CODE, "사용할 수 없는 QR 코드입니다.");
        }

        Double distance = target.distanceMeters();
        if (distance == null) {
            throw new BusinessException(ErrorCode.LOCATION_OUT_OF_RANGE,
                    "카페 위치 정보가 등록되지 않아 위치 인증을 할 수 없습니다.");
        }
        if (distance > RADIUS_METERS) {
            throw new BusinessException(ErrorCode.LOCATION_OUT_OF_RANGE,
                    "카페 반경 100m 안에서만 인증할 수 있습니다. (현재 약 %dm)".formatted(Math.round(distance)));
        }

        Instant now = clock.instant();
        repository.findLatestReportAt(userId, target.cafeId()).ifPresent(latest -> {
            Instant availableAt = latest.plus(REPORT_COOLDOWN);
            if (availableAt.isAfter(now)) {
                long minutes = Math.max(1, (Duration.between(now, availableAt).toSeconds() + 59) / 60);
                throw new BusinessException(ErrorCode.REPORT_COOLDOWN,
                        "같은 카페에는 60분 후에 다시 제보할 수 있습니다. (약 %d분 남음)".formatted(minutes));
            }
        });

        // 이전 미사용 세션 REVOKED + 새 세션 저장을 SQL 한 문장으로 처리 (원자적)
        SessionRow session = repository.insertSession(userId, target.cafeId(), target.cafeName(), now);
        return toResponse(session, Math.round(distance), now);
    }

    /** 이 카페에 대해 아직 유효한(15분 이내, 미사용) 인증이 있으면 반환, 없으면 null. */
    public FieldAuthResponse findCurrent(String principal, String cafeIdValue) {
        long userId = parseUserId(principal);
        long cafeId = parsePositiveId(cafeIdValue, ErrorCode.INVALID_INPUT_VALUE);
        Instant now = clock.instant();
        return repository.findLatestUnusedActiveSession(userId, cafeId)
                .filter(session -> !isExpired(session, now))
                .map(session -> toResponse(session, null, now))
                .orElse(null);
    }

    /**
     * 제보 API 에서 사용하는 visitToken 검증. 통과하면 session_id 를 반환한다.
     * <p>
     * 제보를 저장할 때 reports.session_id 에 이 값을 넣으면(UNIQUE) 같은 visitToken 으로 두 번 제보할 수 없다.
     */
    public long verifyVisitToken(String principal, String visitToken, long cafeId) {
        long userId = parseUserId(principal);
        long sessionId = parsePositiveId(visitToken, ErrorCode.FIELD_AUTH_REQUIRED);
        SessionRow session = repository.findSession(sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.FIELD_AUTH_REQUIRED));

        if (session.userId() != userId || session.cafeId() != cafeId) {
            throw new BusinessException(ErrorCode.FIELD_AUTH_REQUIRED);
        }
        if (!ACTIVE.equals(session.status()) || session.used()) {
            throw new BusinessException(ErrorCode.FIELD_AUTH_REQUIRED, "이미 사용되었거나 취소된 현장 인증입니다.");
        }
        if (isExpired(session, clock.instant())) {
            throw new BusinessException(ErrorCode.FIELD_AUTH_REQUIRED, "현장 인증 시간(15분)이 만료되었습니다. 다시 인증해 주세요.");
        }
        return session.sessionId();
    }

    private boolean isExpired(SessionRow session, Instant now) {
        return !now.isBefore(session.authenticatedAt().plus(SESSION_TTL));
    }

    private FieldAuthResponse toResponse(SessionRow session, Long distanceMeters, Instant now) {
        Instant expiresAt = session.authenticatedAt().plus(SESSION_TTL);
        long remaining = Math.max(0, Duration.between(now, expiresAt).toSeconds());
        return new FieldAuthResponse(
                Long.toString(session.sessionId()),
                Long.toString(session.cafeId()),
                session.cafeName(),
                distanceMeters,
                session.authenticatedAt(),
                expiresAt,
                remaining);
    }

    private long parseUserId(String principal) {
        if (principal == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        try {
            return Long.parseLong(principal);
        } catch (NumberFormatException exception) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
    }

    private long parsePositiveId(String value, ErrorCode errorCode) {
        if (value == null || !value.strip().matches("[0-9]{1,18}")) {
            throw new BusinessException(errorCode);
        }
        long id = Long.parseLong(value.strip());
        if (id <= 0) {
            throw new BusinessException(errorCode);
        }
        return id;
    }
}
