/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

/**
 * The Hibernate filter that keeps people inside their brand. It is switched on for every session and its parameter
 * comes from {@link com.moviq.backend.security.BrandContext}: one brand for people bound to a brand (or the brand an
 * all-brands user picked at the top of the portal), or {@link #ALL} for owners and all-brands users.
 * <p>The filter also applies when one record is loaded by id, so another brand's record is simply "not found".
 */
public final class BrandFilter {

    public static final String NAME = "brandFilter";
    public static final String PARAM = "brandId";
    /** No brand limit. */
    public static final String ALL = "ffffffff-ffff-ffff-ffff-ffffffffffff";
    public static final String CONDITION =
            "(:" + PARAM + " = cast('" + ALL + "' as uuid) or {alias}.brand_id = :" + PARAM + ")";
    public static final String CONDITION_ON_ID =
            "(:" + PARAM + " = cast('" + ALL + "' as uuid) or {alias}.id = :" + PARAM + ")";

    private BrandFilter() {
    }
}
