/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

/** A change of stock: restocked, issued (taken out, e.g. packed), or corrected. */
public enum MovementType {
    RESTOCK, ISSUE, ADJUST
}
