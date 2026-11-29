/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.security;

import java.util.UUID;
import java.util.function.Supplier;

/** Gives Hibernate's brand filter its parameter for each session (see BrandFilter). */
public class BrandFilterResolver implements Supplier<UUID> {

    @Override
    public UUID get() {
        return BrandContext.filterValue();
    }
}
