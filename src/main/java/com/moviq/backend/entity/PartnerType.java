/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

public enum PartnerType {
    CUSTOMER("CUS"),
    AGENT("AGT"),
    CARRIER("CAR"),
    VENDOR("VEN");

    private final String prefix;

    PartnerType(String prefix) {
        this.prefix = prefix;
    }

    public String prefix() {
        return prefix;
    }
}
