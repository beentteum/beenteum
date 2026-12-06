package com.beentteum.auth.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record SignupRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,16}$",
                message = "비밀번호 조건을 확인해 주세요."
        )
        String password,
        @NotBlank @Pattern(regexp = "^[가-힣a-zA-Z]{2,10}$") String nickname,
        @NotBlank @Pattern(regexp = "^01[0-9]-?\\d{3,4}-?\\d{4}$") String phoneNumber,
        @NotEmpty List<@Valid ConsentRequest> consents
) {
}
