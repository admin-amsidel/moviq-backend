/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.security;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Resolves the company (tenant) of the current unit of work.
 * An explicit override (system jobs, seeding, device ingestion) wins over the signed-in user's JWT claim.
 */
public final class TenantContext {

    /** Used when no tenant is known: matches no rows, so nothing leaks. */
    public static final UUID NONE = new UUID(0L, 0L);
    public static final String CLAIM = "cid";

    private static final ThreadLocal<UUID> OVERRIDE = new ThreadLocal<>();

    private TenantContext() {
    }

    public static Optional<UUID> current() {
        UUID override = OVERRIDE.get();
        if (override != null) {
            return Optional.of(override);
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt && jwt.getClaimAsString(CLAIM) != null) {
            return Optional.of(UUID.fromString(jwt.getClaimAsString(CLAIM)));
        }
        return Optional.empty();
    }

    public static UUID require() {
        return current().orElseThrow(() -> new IllegalStateException("No company in the current context"));
    }

    /** Runs the work as the given company, restoring the previous value afterwards. */
    public static <T> T callAs(UUID companyId, Supplier<T> work) {
        UUID previous = OVERRIDE.get();
        OVERRIDE.set(companyId);
        try {
            return work.get();
        } finally {
            if (previous == null) {
                OVERRIDE.remove();
            } else {
                OVERRIDE.set(previous);
            }
        }
    }

    public static void runAs(UUID companyId, Runnable work) {
        callAs(companyId, () -> {
            work.run();
            return null;
        });
    }
}
