/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

/** How a fleet unit moves: by air, by sea (with rivers, ports and coasts) or over land (road and rail). */
public enum TransportClass {
    AIR(750, 1.05),
    SEA(28, 1.2),
    LAND(45, 1.3);

    /** Average speed for travel estimates when a kind of unit has none of its own. */
    private final int defaultSpeedKmh;
    /** Real routes are longer than the straight line between two stations. */
    private final double routeFactor;

    TransportClass(int defaultSpeedKmh, double routeFactor) {
        this.defaultSpeedKmh = defaultSpeedKmh;
        this.routeFactor = routeFactor;
    }

    public int defaultSpeedKmh() {
        return defaultSpeedKmh;
    }

    public double routeFactor() {
        return routeFactor;
    }
}
