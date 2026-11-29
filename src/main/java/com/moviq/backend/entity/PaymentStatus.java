/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

/** How much of what a booking's customer was invoiced is paid (from its payments and refunds). */
public enum PaymentStatus {
    UNPAID, PARTIALLY_PAID, FULLY_PAID, OVERPAID, REFUNDED
}
