/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

/** Who a menu access row is for. */
public enum AccessSubject {
    /** A user category: ADMIN, EMPLOYEE, CUSTOMER, AGENT, DRIVER (key = the role name). Owners always have everything. */
    ROLE,
    /** One person (key = the user's id): when they have rows, only those count. */
    USER
}
