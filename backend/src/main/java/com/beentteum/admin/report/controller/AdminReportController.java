package com.beentteum.admin.report.controller;

import com.beentteum.admin.report.dto.AdminReportDtos.Detail;
import com.beentteum.admin.report.dto.AdminReportDtos.Page;
import com.beentteum.admin.report.dto.AdminReportDtos.Search;
import com.beentteum.admin.report.dto.AdminReportDtos.StatusChange;
import com.beentteum.admin.report.service.AdminReportService;
import com.beentteum.common.response.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** ADMIN 권한 검사는 SecurityConfig 의 /api/admin/** 규칙이 한다. */
@RestController
@RequestMapping("/api/admin/reports")
public class AdminReportController {

    private final AdminReportService service;

    public AdminReportController(AdminReportService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<Page> search(@Valid @ModelAttribute Search search) {
        return ApiResponse.success(service.search(search));
    }

    @GetMapping("/{reportId}")
    public ApiResponse<Detail> detail(@PathVariable long reportId) {
        return ApiResponse.success(service.detail(reportId));
    }

    @PatchMapping("/{reportId}/status")
    public ApiResponse<Detail> changeStatus(@AuthenticationPrincipal String userId,
                                            @PathVariable long reportId,
                                            @Valid @RequestBody StatusChange change) {
        return ApiResponse.success(service.changeStatus(userId, reportId, change));
    }
}
