package com.beentteum.admin.report;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.beentteum.admin.report.dto.AdminReportDtos.Detail;
import com.beentteum.admin.report.dto.AdminReportDtos.ReportStatus;
import com.beentteum.admin.report.dto.AdminReportDtos.Search;
import com.beentteum.admin.report.dto.AdminReportDtos.StatusChange;
import com.beentteum.admin.report.repository.AdminReportRepository;
import com.beentteum.admin.report.service.AdminReportService;
import com.beentteum.audit.AuditAction;
import com.beentteum.audit.AuditTargetType;
import com.beentteum.audit.service.AuditLogService;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AdminReportServiceTest {

    private final AdminReportRepository repository = mock(AdminReportRepository.class);
    private final AuditLogService audit = mock(AuditLogService.class);
    private final AdminReportService service = new AdminReportService(repository, audit);

    @Test
    void statusChangeUpdatesAndRecordsHistory() {
        when(repository.isActiveAdmin(3)).thenReturn(true);
        when(repository.lockStatus(5)).thenReturn(Optional.of("PENDING"));
        when(repository.findDetail(5)).thenReturn(Optional.of(mock(Detail.class)));

        service.changeStatus("3", 5, new StatusChange(ReportStatus.EXCLUDED, " duplicate "));

        verify(repository).updateStatus(5, "EXCLUDED");
        verify(audit).record(3, AuditTargetType.REPORT, 5, AuditAction.STATUS_CHANGE,
                Map.of("status", "PENDING"), Map.of("status", "EXCLUDED", "reason", "duplicate"));
    }

    @Test
    void sameStatusIsRejectedWithoutHistory() {
        when(repository.isActiveAdmin(3)).thenReturn(true);
        when(repository.lockStatus(5)).thenReturn(Optional.of("EXCLUDED"));

        assertError(() -> service.changeStatus("3", 5, new StatusChange(ReportStatus.EXCLUDED, null)),
                ErrorCode.RESOURCE_CONFLICT);
        verifyNothingChanged();
    }

    @Test
    void inactiveAdminCannotChange() {
        assertError(() -> service.changeStatus("3", 5, new StatusChange(ReportStatus.VALID, null)),
                ErrorCode.UNAUTHORIZED);
        verifyNothingChanged();
    }

    @Test
    void unknownReportIsNotFound() {
        when(repository.isActiveAdmin(3)).thenReturn(true);
        when(repository.lockStatus(5)).thenReturn(Optional.empty());

        assertError(() -> service.changeStatus("3", 5, new StatusChange(ReportStatus.VALID, null)),
                ErrorCode.RESOURCE_NOT_FOUND);
        verifyNothingChanged();
    }

    @Test
    void reportCodeIsAcceptedAsSearchValue() {
        Search search = new Search(null, "RPT-20261019-0842", null, null, null, null, null, null, null);

        service.search(search);

        verify(repository).find(search, 842L);
    }

    @Test
    void badReportIdIsRejected() {
        assertError(() -> service.search(new Search(null, "abc", null, null, null, null, null, null, null)),
                ErrorCode.INVALID_INPUT_VALUE);
    }

    @Test
    void missingDetailIsNotFound() {
        assertError(() -> service.detail(999999), ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    void reversedPeriodIsRejected() {
        Search search = new Search(null, null, java.time.LocalDate.of(2026, 12, 2),
                java.time.LocalDate.of(2026, 12, 1), null, null, null, null, null);

        assertError(() -> service.search(search), ErrorCode.INVALID_INPUT_VALUE);
    }

    private void verifyNothingChanged() {
        verify(repository, never()).updateStatus(anyLong(), any());
        verify(audit, never()).record(anyLong(), any(), anyLong(), any(), any(), any());
    }

    private void assertError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> org.assertj.core.api.Assertions.assertThat(e.getErrorCode()).isEqualTo(code));
    }
}
