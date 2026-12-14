package com.beentteum.admin.analysis;

import com.beentteum.admin.analysis.AdminAnalysisDtos.Detail;
import com.beentteum.admin.analysis.AdminAnalysisDtos.Page;
import com.beentteum.admin.analysis.AdminAnalysisDtos.Search;
import com.beentteum.common.response.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/analysis/cafes")
public class AdminAnalysisController {

    private final AdminAnalysisService service;

    public AdminAnalysisController(AdminAnalysisService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<Page> cafes(@Valid @ModelAttribute Search search) {
        return ApiResponse.success(service.cafes(search));
    }

    @GetMapping("/{cafeId}")
    public ApiResponse<Detail> cafe(@PathVariable long cafeId, @Valid @ModelAttribute Search search) {
        return ApiResponse.success(service.cafe(cafeId, search));
    }
}
