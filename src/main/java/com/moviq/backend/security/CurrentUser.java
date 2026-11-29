/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.security;

import com.moviq.backend.entity.Role;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * The signed-in user as carried by the access token: who they are, their category (role), the brand they are bound to
 * (null = every brand) and, for customers and agents, the partner they act for.
 */
public record CurrentUser(UUID userId, String username, String fullName, UUID companyId, UUID partnerId, Role role,
        UUID brandId) {

    public static CurrentUser get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            throw new IllegalStateException("No signed-in user");
        }
        return new CurrentUser(UUID.fromString(jwt.getSubject()), jwt.getClaimAsString("username"),
                jwt.getClaimAsString("name"), UUID.fromString(jwt.getClaimAsString("cid")), uuid(jwt.getClaimAsString("pid")),
                Role.valueOf(jwt.getClaimAsString("role")), uuid(jwt.getClaimAsString("bid")));
    }

    public boolean has(Role r) {
        return role == r;
    }

    /** Company staff: owners, admins and employees (not customers, agents or drivers). */
    public boolean isStaff() {
        return role.isStaff();
    }

    public boolean isOwner() {
        return role == Role.OWNER;
    }

    /** Works across every brand: owners, and anyone without a brand. */
    public boolean allBrands() {
        return role == Role.OWNER || brandId == null;
    }

    private static UUID uuid(String value) {
        return value == null || value.isBlank() ? null : UUID.fromString(value);
    }
}
