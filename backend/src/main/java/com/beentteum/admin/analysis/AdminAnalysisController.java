package com.beentteum.admin.analysis;

import com.beentteum.admin.analysis.AdminAnalysisDtos.Detail;
import com.beentteum.admin.analysis.AdminAnalysisDtos.Page;
import com.beentteum.admin.analysis.AdminAnalysisDtos.Search;
import com.beentteum.admin.validation.AdminCafeAccessValidator;
import com.beentteum.common.response.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/analysis/cafes")
public class AdminAnalysisController {

    private final AdminAnalysisService service;
    private final AdminCafeAccessValidator accessValidator;

    public AdminAnalysisController(AdminAnalysisService service, AdminCafeAccessValidator accessValidator) {
        this.service = service;
        this.accessValidator = accessValidator;
    }

    @GetMapping
    public ApiResponse<Page> cafes(@AuthenticationPrincipal String userId,
                                   @Valid @ModelAttribute Search search) {
        accessValidator.validateAdmin(userId);
        return ApiResponse.success(service.cafes(search));
    }

    @GetMapping("/{cafeId}")
    public ApiResponse<Detail> cafe(@AuthenticationPrincipal String userId, @PathVariable long cafeId,
                                    @Valid @ModelAttribute Search search) {
        accessValidator.validateAdmin(userId);
        return ApiResponse.success(service.cafe(cafeId, search));
    }
}
