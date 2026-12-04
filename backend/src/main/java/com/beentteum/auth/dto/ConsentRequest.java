package com.beentteum.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ConsentRequest(
        @NotBlank @Size(max = 30) String code,
        @NotBlank @Size(max = 20) String version,
        @NotNull Boolean accepted
) {
}
