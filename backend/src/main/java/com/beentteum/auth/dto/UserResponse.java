package com.beentteum.auth.dto;

public record UserResponse(
        Long userId,
        String email,
        String nickname,
        String role
) {
}
