/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

/**
 * Where a shipment is. Each station update gives one of these; DELIVERED and RETURNED end the journey. CANCELLED is
 * set only when its booking is cancelled before the shipment moved (not offered as an update).
 */
public enum ShipmentStatus {
    CREATED, READY_FOR_DISPATCH, PICKED_UP, ARRIVED_AT_STATION, PROCESSING_AT_STATION, DEPARTED_FROM_STATION, IN_TRANSIT,
    OUT_FOR_DELIVERY, DELIVERED, DELIVERY_FAILED, ON_HOLD, RETURNED, CANCELLED;

    /** No more updates after these. */
    public boolean finished() {
        return this == DELIVERED || this == RETURNED || this == CANCELLED;
    }

    /** These happen at a station, so the update names it. */
    public boolean atStation() {
        return this == ARRIVED_AT_STATION || this == PROCESSING_AT_STATION || this == DEPARTED_FROM_STATION;
    }

    /** The shipment has left the shipper: its booking, packages and bundles are in transit from here on. */
    public boolean moving() {
        return this != CREATED && this != READY_FOR_DISPATCH && this != CANCELLED;
    }
}
