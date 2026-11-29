/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

/**
 * A booking's life: BOOKED (it can still be changed), CONFIRMED (the shipment is confirmed: no more changes), then
 * IN_TRANSIT and DELIVERED from shipment tracking, or CANCELLED (its packages and bundles are free again).
 */
public enum BookingStatus {
    BOOKED, CONFIRMED, IN_TRANSIT, DELIVERED, RETURNED, CANCELLED;

    /** Still holds its packages and bundles. */
    public boolean active() {
        return this != CANCELLED;
    }
}
