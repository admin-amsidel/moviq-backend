/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.entity.Role;
import com.moviq.backend.validation.ValidPassword;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class UserRequests {

    private UserRequests() {
    }

    public record CreateUser(
            @NotBlank @Size(min = 3, max = 60) @Pattern(regexp = "[A-Za-z0-9._@-]+",
                    message = "letters, digits and . _ @ - only") String username,
            @NotBlank @Size(max = 120) String fullName,
            @Email String email,
            String phone,
            @NotNull Role role,
            UUID brandId,
            UUID partnerId,
            /** For drivers: the crew record they sign in as. */
            UUID crewId,
            @NotBlank @ValidPassword String password) {
    }

    public record UpdateUser(
            @NotBlank @Size(max = 120) String fullName,
            @Email String email,
            String phone,
            @NotNull Role role,
            UUID brandId,
            UUID partnerId,
            /** For drivers: the crew record they sign in as. */
            UUID crewId,
            /** Empty: stays as it is. */
            Boolean active) {
    }

    public record ResetPassword(@NotBlank @ValidPassword String password) {
    }
}
