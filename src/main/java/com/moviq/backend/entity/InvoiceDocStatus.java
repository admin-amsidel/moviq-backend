/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

/** One invoice: issued, partly paid, paid (from the payments against it), or cancelled. */
public enum InvoiceDocStatus {
    ISSUED, PARTIALLY_PAID, PAID, CANCELLED;

    public boolean active() {
        return this != CANCELLED;
    }
}
