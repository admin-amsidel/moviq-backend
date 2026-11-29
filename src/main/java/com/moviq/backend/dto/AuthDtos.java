/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.validation.ValidPassword;
import jakarta.validation.constraints.NotBlank;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record ChangePasswordRequest(@NotBlank String currentPassword,
            @NotBlank @ValidPassword String newPassword) {
    }

    public record TokenResponse(String accessToken, String refreshToken, long expiresIn, UserDto user) {
    }
}
