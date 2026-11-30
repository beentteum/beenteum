package com.beentteum.cafe.controller;

import com.beentteum.cafe.dto.CafeComparisonQuery;
import com.beentteum.cafe.dto.CafeComparisonResponse;
import com.beentteum.cafe.service.CafeComparisonService;
import com.beentteum.common.response.ApiResponse;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CafeComparisonController {

    private final CafeComparisonService service;

    public CafeComparisonController(CafeComparisonService service) {
        this.service = service;
    }

    @GetMapping("/api/cafes/comparison")
    public ApiResponse<CafeComparisonResponse> compare(@RequestParam MultiValueMap<String, String> params) {
        var query = new CafeComparisonQuery(params.get("cafeIds"), params.get("originLat"), params.get("originLng"));
        return ApiResponse.success(service.compare(query));
    }
}
