package com.beentteum.fieldauth.controller;

import com.beentteum.common.response.ApiResponse;
import com.beentteum.fieldauth.dto.FieldAuthRequest;
import com.beentteum.fieldauth.dto.FieldAuthResponse;
import com.beentteum.fieldauth.service.FieldAuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 현장 인증(QR + GPS) API. 회원 전용 (SecurityConfig 의 anyRequest().authenticated()).
 */
@RestController
@RequestMapping("/api/field-auth")
public class FieldAuthController {

    private final FieldAuthService service;

    public FieldAuthController(FieldAuthService service) {
        this.service = service;
    }

    /** QR + 위치 인증. 성공 시 201 + visitToken(15분 유효). */
    @PostMapping("/sessions")
    public ResponseEntity<ApiResponse<FieldAuthResponse>> authenticate(
            @AuthenticationPrincipal String userId,
            @Valid @RequestBody FieldAuthRequest request) {
        FieldAuthResponse response = service.authenticate(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("현장 인증이 완료되었습니다.", response));
    }

    /** 이 카페에 대해 아직 유효한 인증 조회. 없으면 data = null. */
    @GetMapping("/sessions/current")
    public ApiResponse<FieldAuthResponse> current(
            @AuthenticationPrincipal String userId,
            @RequestParam(required = false) String cafeId) {
        FieldAuthResponse response = service.findCurrent(userId, cafeId);
        if (response == null) {
            return ApiResponse.<FieldAuthResponse>success("유효한 현장 인증이 없습니다.", null);
        }
        return ApiResponse.success(response);
    }
}
