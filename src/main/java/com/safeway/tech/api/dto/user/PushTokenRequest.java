package com.safeway.tech.api.dto.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PushTokenRequest(
        @NotBlank(message = "Push token is required")
        @Size(max = 255, message = "Push token must have at most 255 characters")
        String token,

        @Size(max = 20, message = "Platform must have at most 20 characters")
        String platform
) {
}
