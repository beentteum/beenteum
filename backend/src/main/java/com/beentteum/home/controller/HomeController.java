package com.beentteum.home.controller;

import com.beentteum.common.response.ApiResponse;
import com.beentteum.home.dto.HomeSummaryResponse;
import com.beentteum.home.service.HomeSummaryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/home")
public class HomeController {

    private final HomeSummaryService service;

    public HomeController(HomeSummaryService service) {
        this.service = service;
    }

    @GetMapping("/summary")
    public ApiResponse<HomeSummaryResponse> getSummary() {
        return ApiResponse.success(service.getSummary());
    }
}
