/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.security;

import com.moviq.backend.entity.BrandFilter;
import com.moviq.backend.entity.Role;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Which brand the current unit of work is limited to.
 * <ul>
 *   <li>People bound to a brand (the {@code bid} claim): always that brand.</li>
 *   <li>Owners and all-brands users: every brand, or the one they picked at the top of the portal (X-Brand-Id).</li>
 *   <li>System work (first start, device ingestion, public tracking): every brand unless set with {@link #callAs}.</li>
 * </ul>
 */
public final class BrandContext {

    public static final UUID ALL = UUID.fromString(BrandFilter.ALL);
    public static final String HEADER = "X-Brand-Id";

    private static final ThreadLocal<UUID> OVERRIDE = new ThreadLocal<>();
    private static final ThreadLocal<UUID> PICKED = new ThreadLocal<>();

    private BrandContext() {
    }

    /** The brand to filter on, or {@link #ALL}. */
    public static UUID filterValue() {
        UUID override = OVERRIDE.get();
        if (override != null) {
            return override;
        }
        return bound().or(() -> Optional.ofNullable(PICKED.get())).orElse(ALL);
    }

    /** The brand the signed-in person is bound to; empty for owners and all-brands users. */
    public static Optional<UUID> bound() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            String role = jwt.getClaimAsString("role");
            String bid = jwt.getClaimAsString("bid");
            if (!Role.OWNER.name().equals(role) && bid != null && !bid.isBlank()) {
                return Optional.of(UUID.fromString(bid));
            }
        }
        return Optional.empty();
    }

    /** The brand an all-brands user picked for this request, if any. */
    public static Optional<UUID> picked() {
        return Optional.ofNullable(PICKED.get());
    }

    static void pick(UUID brandId) {
        if (brandId == null) {
            PICKED.remove();
        } else {
            PICKED.set(brandId);
        }
    }

    /** Runs the work limited to the given brand ({@link #ALL} = every brand), restoring the previous value afterwards. */
    public static <T> T callAs(UUID brandId, Supplier<T> work) {
        UUID previous = OVERRIDE.get();
        OVERRIDE.set(brandId);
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
}
