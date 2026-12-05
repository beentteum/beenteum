package com.beentteum.fieldauth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import com.beentteum.fieldauth.dto.FieldAuthRequest;
import com.beentteum.fieldauth.dto.FieldAuthResponse;
import com.beentteum.fieldauth.repository.FieldAuthRepository;
import com.beentteum.fieldauth.repository.FieldAuthRepository.QrTarget;
import com.beentteum.fieldauth.repository.FieldAuthRepository.SessionRow;
import org.junit.jupiter.api.Test;

class FieldAuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
    private static final FieldAuthRequest REQUEST = new FieldAuthRequest(" qr-abc ", 37.54, 127.05);

    private final FieldAuthRepository repository = mock(FieldAuthRepository.class);
    private final FieldAuthService service = new FieldAuthService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void 반경_100m_이내면_세션을_발급한다() {
        when(repository.findQrTarget("qr-abc", 37.54, 127.05))
                .thenReturn(Optional.of(new QrTarget(10L, "빈틈카페", "ACTIVE", "ACTIVE", 42.4)));
        when(repository.findLatestReportAt(7L, 10L)).thenReturn(Optional.empty());
        when(repository.insertSession(7L, 10L, "빈틈카페", NOW))
                .thenReturn(new SessionRow(55L, 7L, 10L, "빈틈카페", "ACTIVE", NOW, false));

        FieldAuthResponse response = service.authenticate("7", REQUEST);

        assertThat(response.visitToken()).isEqualTo("55");
        assertThat(response.cafeId()).isEqualTo("10");
        assertThat(response.distanceMeters()).isEqualTo(42L);
        assertThat(response.expiresAt()).isEqualTo(NOW.plusSeconds(15 * 60));
        assertThat(response.remainingSeconds()).isEqualTo(15 * 60);
        verify(repository).insertSession(7L, 10L, "빈틈카페", NOW);
    }

    @Test
    void 경계값_100m는_통과한다() {
        when(repository.findQrTarget("qr-abc", 37.54, 127.05))
                .thenReturn(Optional.of(new QrTarget(10L, "빈틈카페", "ACTIVE", "ACTIVE", 100.0)));
        when(repository.findLatestReportAt(7L, 10L)).thenReturn(Optional.empty());
        when(repository.insertSession(7L, 10L, "빈틈카페", NOW))
                .thenReturn(new SessionRow(1L, 7L, 10L, "빈틈카페", "ACTIVE", NOW, false));

        assertThat(service.authenticate("7", REQUEST).visitToken()).isEqualTo("1");
    }

    @Test
    void 없는_QR이나_비활성_QR_카페는_INVALID_QR_CODE() {
        when(repository.findQrTarget("qr-abc", 37.54, 127.05)).thenReturn(Optional.empty());
        expectError(() -> service.authenticate("7", REQUEST), ErrorCode.INVALID_QR_CODE);

        when(repository.findQrTarget("qr-abc", 37.54, 127.05))
                .thenReturn(Optional.of(new QrTarget(10L, "c", "REVOKED", "ACTIVE", 1.0)));
        expectError(() -> service.authenticate("7", REQUEST), ErrorCode.INVALID_QR_CODE);

        when(repository.findQrTarget("qr-abc", 37.54, 127.05))
                .thenReturn(Optional.of(new QrTarget(10L, "c", "ACTIVE", "INACTIVE", 1.0)));
        expectError(() -> service.authenticate("7", REQUEST), ErrorCode.INVALID_QR_CODE);

        verify(repository, never()).insertSession(anyLong(), anyLong(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void 반경_밖이거나_카페_위치가_없으면_LOCATION_OUT_OF_RANGE() {
        when(repository.findQrTarget("qr-abc", 37.54, 127.05))
                .thenReturn(Optional.of(new QrTarget(10L, "c", "ACTIVE", "ACTIVE", 100.6)));
        assertThatThrownBy(() -> service.authenticate("7", REQUEST))
                .isInstanceOfSatisfying(BusinessException.class, error -> {
                    assertThat(error.getErrorCode()).isEqualTo(ErrorCode.LOCATION_OUT_OF_RANGE);
                    assertThat(error.getMessage()).contains("101m");
                });

        when(repository.findQrTarget("qr-abc", 37.54, 127.05))
                .thenReturn(Optional.of(new QrTarget(10L, "c", "ACTIVE", "ACTIVE", null)));
        expectError(() -> service.authenticate("7", REQUEST), ErrorCode.LOCATION_OUT_OF_RANGE);
    }

    @Test
    void 같은_카페_60분_이내_제보가_있으면_REPORT_COOLDOWN() {
        when(repository.findQrTarget("qr-abc", 37.54, 127.05))
                .thenReturn(Optional.of(new QrTarget(10L, "c", "ACTIVE", "ACTIVE", 5.0)));
        when(repository.findLatestReportAt(7L, 10L)).thenReturn(Optional.of(NOW.minusSeconds(20 * 60)));

        assertThatThrownBy(() -> service.authenticate("7", REQUEST))
                .isInstanceOfSatisfying(BusinessException.class, error -> {
                    assertThat(error.getErrorCode()).isEqualTo(ErrorCode.REPORT_COOLDOWN);
                    assertThat(error.getMessage()).contains("40분");
                });
        verify(repository, never()).insertSession(anyLong(), anyLong(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void 마지막_제보_후_정확히_60분이_지나면_다시_인증할_수_있다() {
        when(repository.findQrTarget("qr-abc", 37.54, 127.05))
                .thenReturn(Optional.of(new QrTarget(10L, "c", "ACTIVE", "ACTIVE", 5.0)));
        when(repository.findLatestReportAt(7L, 10L)).thenReturn(Optional.of(NOW.minusSeconds(60 * 60)));
        when(repository.insertSession(7L, 10L, "c", NOW))
                .thenReturn(new SessionRow(2L, 7L, 10L, "c", "ACTIVE", NOW, false));

        assertThat(service.authenticate("7", REQUEST).visitToken()).isEqualTo("2");
    }

    @Test
    void 로그인_정보가_없으면_UNAUTHORIZED() {
        expectError(() -> service.authenticate(null, REQUEST), ErrorCode.UNAUTHORIZED);
        expectError(() -> service.authenticate("abc", REQUEST), ErrorCode.UNAUTHORIZED);
    }

    @Test
    void 현재_인증은_15분_이내만_반환한다() {
        when(repository.findLatestUnusedActiveSession(7L, 10L))
                .thenReturn(Optional.of(new SessionRow(3L, 7L, 10L, "c", "ACTIVE", NOW.minusSeconds(14 * 60), false)));
        FieldAuthResponse current = service.findCurrent("7", "10");
        assertThat(current).isNotNull();
        assertThat(current.remainingSeconds()).isEqualTo(60);
        assertThat(current.distanceMeters()).isNull();

        when(repository.findLatestUnusedActiveSession(7L, 10L))
                .thenReturn(Optional.of(new SessionRow(3L, 7L, 10L, "c", "ACTIVE", NOW.minusSeconds(15 * 60), false)));
        assertThat(service.findCurrent("7", "10")).isNull();

        expectError(() -> service.findCurrent("7", null), ErrorCode.INVALID_INPUT_VALUE);
        expectError(() -> service.findCurrent("7", "abc"), ErrorCode.INVALID_INPUT_VALUE);
        expectError(() -> service.findCurrent("7", "0"), ErrorCode.INVALID_INPUT_VALUE);
    }

    @Test
    void visitToken_검증은_본인_같은카페_미사용_15분이내만_통과() {
        SessionRow valid = new SessionRow(9L, 7L, 10L, "c", "ACTIVE", NOW.minusSeconds(60), false);
        when(repository.findSession(9L)).thenReturn(Optional.of(valid));
        assertThat(service.verifyVisitToken("7", "9", 10L)).isEqualTo(9L);

        expectError(() -> service.verifyVisitToken("8", "9", 10L), ErrorCode.FIELD_AUTH_REQUIRED);
        expectError(() -> service.verifyVisitToken("7", "9", 11L), ErrorCode.FIELD_AUTH_REQUIRED);
        expectError(() -> service.verifyVisitToken("7", "x", 10L), ErrorCode.FIELD_AUTH_REQUIRED);

        when(repository.findSession(9L)).thenReturn(Optional.of(
                new SessionRow(9L, 7L, 10L, "c", "ACTIVE", NOW.minusSeconds(60), true)));
        expectError(() -> service.verifyVisitToken("7", "9", 10L), ErrorCode.FIELD_AUTH_REQUIRED);

        when(repository.findSession(9L)).thenReturn(Optional.of(
                new SessionRow(9L, 7L, 10L, "c", "REVOKED", NOW.minusSeconds(60), false)));
        expectError(() -> service.verifyVisitToken("7", "9", 10L), ErrorCode.FIELD_AUTH_REQUIRED);

        when(repository.findSession(9L)).thenReturn(Optional.of(
                new SessionRow(9L, 7L, 10L, "c", "ACTIVE", NOW.minusSeconds(15 * 60), false)));
        expectError(() -> service.verifyVisitToken("7", "9", 10L), ErrorCode.FIELD_AUTH_REQUIRED);

        when(repository.findSession(404L)).thenReturn(Optional.empty());
        expectError(() -> service.verifyVisitToken("7", "404", 10L), ErrorCode.FIELD_AUTH_REQUIRED);
    }

    private void expectError(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo(code));
    }
}
