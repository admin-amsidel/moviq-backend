/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

/**
 * A bundle's life: OPEN (packages are added and removed), CLOSED (sealed for transport; reopened to change), then
 * BOOKED, IN_TRANSIT and DELIVERED with bookings and shipments, or CANCELLED.
 */
public enum BundleStatus {
    OPEN, CLOSED, BOOKED, IN_TRANSIT, DELIVERED, CANCELLED;

    /** Holds its packages: a package in an active bundle is not put in another one unless explicitly permitted. */
    public boolean active() {
        return this != DELIVERED && this != CANCELLED;
    }
}
