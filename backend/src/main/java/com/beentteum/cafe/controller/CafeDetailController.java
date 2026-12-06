package com.beentteum.cafe.controller;

import com.beentteum.common.response.ApiResponse;
import com.beentteum.cafe.dto.CafeDetailResponse;
import com.beentteum.cafe.service.CafeDetailService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cafes")
public class CafeDetailController {

    private final CafeDetailService cafeDetailService;

    public CafeDetailController(CafeDetailService cafeDetailService) {
        this.cafeDetailService = cafeDetailService;
    }

    @GetMapping("/{cafeId:\\d+}")
    public ApiResponse<CafeDetailResponse> getCafeDetail(@PathVariable Long cafeId) {
        return ApiResponse.success("카페 상세 정보를 조회했습니다.", cafeDetailService.getCafeDetail(cafeId));
    }
}