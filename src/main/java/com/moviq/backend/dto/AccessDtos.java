/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.entity.AccessSubject;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public final class AccessDtos {

    private AccessDtos() {
    }

    public record MenuNode(String code, String name, String description, int checkpoint, String path, String icon,
            List<MenuNode> children, boolean ownTick) {
    }

    public record MenuAccessEntry(AccessSubject type, String key, String label, List<String> checkpoints) {
    }

    public record SaveAccess(@NotNull List<String> checkpoints) {
    }

    public record BrandRef(UUID id, String code, String name, String palette, String currency) {
    }

    /** What the portal needs after sign-in: my menus, my brands and the colours to show. */
    public record MyAccess(boolean all, List<String> codes, List<MenuNode> menus, String role, UUID brandId,
            List<BrandRef> brands, String palette) {
    }
}
