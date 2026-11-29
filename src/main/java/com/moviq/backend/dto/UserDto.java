/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.entity.AppUser;
import java.time.Instant;
import java.util.UUID;

/** A sign-in: its category ({@code role}) and brand ({@code brandId}, null = every brand). */
public record UserDto(UUID id, String username, String fullName, String email, String phone, String role, UUID brandId,
        UUID companyId, UUID partnerId, UUID crewId, boolean active, boolean locked, boolean mustChangePassword,
        Instant lastLoginAt, Instant createdAt) {

    public static UserDto from(AppUser u) {
        return new UserDto(u.getId(), u.getUsername(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole().name(),
                u.getBrandId(), u.getCompanyId(), u.getPartnerId(), u.getCrewId(), u.isActive(), u.isLocked(),
                u.isMustChangePassword(), u.getLastLoginAt(), u.getCreatedAt());
    }
}
