/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import java.util.EnumSet;
import java.util.Set;

/**
 * Who a signed-in user is, as in Company Portal. OWNER sees every brand and every menu; ADMIN runs a brand (or every
 * brand when they have none); EMPLOYEE works in the menus given to them. CUSTOMER, AGENT and DRIVER are people outside
 * the company: they only ever see their own shipments, bookings and invoices, whatever menus they are given.
 */
public enum Role {
    OWNER,
    ADMIN,
    EMPLOYEE,
    CUSTOMER,
    AGENT,
    DRIVER;

    public static final Set<Role> STAFF = EnumSet.of(OWNER, ADMIN, EMPLOYEE);
    public static final Set<Role> EXTERNAL = EnumSet.of(CUSTOMER, AGENT, DRIVER);

    public boolean isStaff() {
        return STAFF.contains(this);
    }
}
