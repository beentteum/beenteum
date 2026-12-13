package com.beentteum.admin.report.service;

import com.beentteum.admin.report.dto.AdminReportDtos.Detail;
import com.beentteum.admin.report.dto.AdminReportDtos.Page;
import com.beentteum.admin.report.dto.AdminReportDtos.Search;
import com.beentteum.admin.report.dto.AdminReportDtos.StatusChange;
import com.beentteum.admin.report.repository.AdminReportRepository;
import com.beentteum.audit.AuditAction;
import com.beentteum.audit.AuditTargetType;
import com.beentteum.audit.service.AuditLogService;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminReportService {

    /** "842" 또는 화면 표시 형식 "RPT-20261019-0842" */
    private static final Pattern REPORT_ID = Pattern.compile("(?:RPT-\\d{8}-)?(\\d{1,18})");

    private final AdminReportRepository repository;
    private final AuditLogService auditLogService;

    public AdminReportService(AdminReportRepository repository, AuditLogService auditLogService) {
        this.repository = repository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Page search(Search search) {
        if (search.from() != null && search.to() != null && search.from().isAfter(search.to())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "시작일이 종료일보다 늦습니다.");
        }
        Long reportId = parseReportId(search.reportId());
        return new Page(repository.find(search, reportId), search.page(), search.size(),
                repository.count(search, reportId), repository.summary(search));
    }

    @Transactional(readOnly = true)
    public Detail detail(long reportId) {
        return repository.findDetail(reportId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "제보를 찾을 수 없습니다."));
    }

    /**
     * 처리 상태만 바꾼다(사용자가 입력한 혼잡도 등은 수정 불가).
     * 현재 혼잡도는 조회할 때 VALID 제보로 계산하므로 별도 재계산이 없다.
     */
    @Transactional
    public Detail changeStatus(String principal, long reportId, StatusChange change) {
        long adminId = Long.parseLong(principal);
        // JWT 검증은 DB 를 보지 않으므로, 데이터를 바꾸기 전에 관리자 계정이 아직 유효한지 확인
        if (!repository.isActiveAdmin(adminId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "이용할 수 없는 계정입니다. 다시 로그인해 주세요.");
        }
        String before = repository.lockStatus(reportId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "제보를 찾을 수 없습니다."));
        String after = change.status().name();
        if (before.equals(after)) {
            throw new BusinessException(ErrorCode.RESOURCE_CONFLICT, "이미 해당 상태입니다.");
        }

        repository.updateStatus(reportId, after);
        Map<String, String> afterValue = new LinkedHashMap<>();
        afterValue.put("status", after);
        if (change.reason() != null && !change.reason().isBlank()) {
            afterValue.put("reason", change.reason().strip());
        }
        auditLogService.record(adminId, AuditTargetType.REPORT, reportId, AuditAction.STATUS_CHANGE,
                Map.of("status", before), afterValue);
        return detail(reportId);
    }

    private Long parseReportId(String value) {
        if (value.isEmpty()) {
            return null;
        }
        Matcher matcher = REPORT_ID.matcher(value);
        if (!matcher.matches()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "제보 ID 형식이 올바르지 않습니다.");
        }
        return Long.parseLong(matcher.group(1));
    }
}
