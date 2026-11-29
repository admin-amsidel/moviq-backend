/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

/** The type of transfer: how goods travel. */
public enum TransferMode {
    ROAD, RAIL, AIR, SEA, INLAND_WATER, COURIER;

    /** The class of fleet unit this mode needs. */
    public TransportClass transportClass() {
        return switch (this) {
            case AIR -> TransportClass.AIR;
            case SEA, INLAND_WATER -> TransportClass.SEA;
            default -> TransportClass.LAND;
        };
    }
}
