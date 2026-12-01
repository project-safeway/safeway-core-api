package com.safeway.tech.auth.infrastructure.entrypoint.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshTokenRequestV2(
        @NotBlank(message = "Refresh token is required")
        @Size(max = 255, message = "Invalid refresh token")
        String refreshToken
) {
}
