package com.beentteum.mypage.controller;

import com.beentteum.common.response.ApiResponse;
import com.beentteum.mypage.dto.MyPageResponse;
import com.beentteum.mypage.dto.MyPageResponse.FavoriteCafeDto;
import com.beentteum.mypage.dto.MyPageResponse.MyReportDto;
import com.beentteum.mypage.service.MyPageService;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mypage")
public class MyPageController {

    private final MyPageService myPageService;

    public MyPageController(MyPageService myPageService) {
        this.myPageService = myPageService;
    }

    @GetMapping
    public ApiResponse<MyPageResponse> getMyPage(Authentication authentication) {
        Long userId = myPageService.resolveUserId(authentication);
        return ApiResponse.success("마이페이지 정보를 조회했습니다.", myPageService.getMyPage(userId));
    }

    @GetMapping("/reports")
    public ApiResponse<List<MyReportDto>> getMyReports(
            Authentication authentication,
            @RequestParam(defaultValue = "20") int limit
    ) {
        Long userId = myPageService.resolveUserId(authentication);
        return ApiResponse.success("내 제보 내역을 조회했습니다.", myPageService.getMyReports(userId, limit));
    }

    @GetMapping("/favorites")
    public ApiResponse<List<FavoriteCafeDto>> getMyFavorites(Authentication authentication) {
        Long userId = myPageService.resolveUserId(authentication);
        return ApiResponse.success("즐겨찾기 목록을 조회했습니다.", myPageService.getMyFavorites(userId));
    }

    @PostMapping("/favorites/{cafeId:\\d+}")
    public ApiResponse<Void> addFavorite(Authentication authentication, @PathVariable Long cafeId) {
        Long userId = myPageService.resolveUserId(authentication);
        myPageService.addFavorite(userId, cafeId);
        return ApiResponse.success("즐겨찾기에 추가했습니다.");
    }

    @DeleteMapping("/favorites/{cafeId:\\d+}")
    public ApiResponse<Void> removeFavorite(Authentication authentication, @PathVariable Long cafeId) {
        Long userId = myPageService.resolveUserId(authentication);
        myPageService.removeFavorite(userId, cafeId);
        return ApiResponse.success("즐겨찾기에서 삭제했습니다.");
    }
}