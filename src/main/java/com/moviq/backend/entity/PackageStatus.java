/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

/** Where a package is in its life: registered here, then bundled, booked, moving, delivered (Phase 2 menus). */
public enum PackageStatus {
    REGISTERED, BUNDLED, BOOKED, IN_TRANSIT, DELIVERED, CANCELLED;

    /** A package can be changed until it is booked (a booked package is taken off its booking first). */
    public boolean editable() {
        return this == REGISTERED || this == BUNDLED;
    }
}
