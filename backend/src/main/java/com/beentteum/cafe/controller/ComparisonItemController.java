package com.beentteum.cafe.controller;

import com.beentteum.cafe.dto.ComparisonItemResponse;
import com.beentteum.cafe.service.ComparisonItemService;
import com.beentteum.common.response.ApiResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/comparison/items")
public class ComparisonItemController {
    private final ComparisonItemService service;

    public ComparisonItemController(ComparisonItemService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<ComparisonItemResponse> list(@AuthenticationPrincipal String userId) {
        return ApiResponse.success(service.list(userId));
    }

    @PutMapping("/{cafeId}")
    public ApiResponse<ComparisonItemResponse> add(@AuthenticationPrincipal String userId,
                                                   @PathVariable String cafeId) {
        return ApiResponse.success(service.add(userId, cafeId));
    }

    @DeleteMapping("/{cafeId}")
    public ApiResponse<ComparisonItemResponse> remove(@AuthenticationPrincipal String userId,
                                                      @PathVariable String cafeId) {
        return ApiResponse.success(service.remove(userId, cafeId));
    }

    @DeleteMapping
    public ApiResponse<ComparisonItemResponse> clear(@AuthenticationPrincipal String userId) {
        return ApiResponse.success(service.clear(userId));
    }
}
