/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

/** How much of a booking is invoiced (from its invoices; CANCELLED when every invoice it had is cancelled). */
public enum InvoiceStatus {
    NOT_INVOICED, PARTIALLY_INVOICED, FULLY_INVOICED, CANCELLED
}
