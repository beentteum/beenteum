package com.beentteum.auth.controller;

import com.beentteum.auth.dto.AuthResponse;
import com.beentteum.auth.dto.AvailabilityResponse;
import com.beentteum.auth.dto.LoginRequest;
import com.beentteum.auth.dto.SignupRequest;
import com.beentteum.auth.dto.UserResponse;
import com.beentteum.auth.service.AuthService;
import com.beentteum.common.response.ApiResponse;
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

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/signup")
    public ResponseEntity<ApiResponse<UserResponse>> signup(@Valid @RequestBody SignupRequest request) {
        UserResponse user = authService.signup(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("회원가입이 완료되었습니다.", user));
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.success("로그인되었습니다.", authService.login(request, false));
    }

    @PostMapping("/admin/login")
    public ApiResponse<AuthResponse> adminLogin(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.success("관리자 로그인되었습니다.", authService.login(request, true));
    }

    @GetMapping("/me")
    public ApiResponse<UserResponse> currentUser(@AuthenticationPrincipal String userId) {
        return ApiResponse.success(authService.currentUser(userId));
    }

    @GetMapping("/email-availability")
    public ApiResponse<AvailabilityResponse> emailAvailability(
            @RequestParam String email
    ) {
        return ApiResponse.success(authService.emailAvailability(email));
    }

    @GetMapping("/nickname-availability")
    public ApiResponse<AvailabilityResponse> nicknameAvailability(@RequestParam String nickname) {
        return ApiResponse.success(authService.nicknameAvailability(nickname));
    }
}
