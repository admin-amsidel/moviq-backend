/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * A portal menu or sub-menu with its checkpoint number. Access is given per checkpoint in {@link MenuAccess}; giving a
 * menu's checkpoint also gives its sub-menus (except those with their own tick). Rows are kept in step with
 * {@link com.moviq.backend.security.Menus} at start-up. The same for every company.
 */
@Getter
@Setter
@Entity
@Table(name = "menu_item")
public class MenuItem {

    /** Stable name used in code, e.g. SHIP_LIST. */
    @Id
    @Column(length = 40)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(length = 300)
    private String description;

    /** e.g. 2001; a menu's sub-menus share its thousand. */
    @Column(nullable = false, unique = true)
    private int checkpoint;

    @Column(name = "parent_code", length = 40)
    private String parentCode;

    /** Portal address; null for a menu that only holds sub-menus, or for a tick that is not a page. */
    @Column(length = 120)
    private String path;

    /** PrimeIcons name, e.g. pi-truck. */
    @Column(length = 40)
    private String icon;

    @Column(name = "own_tick", nullable = false)
    private boolean ownTick;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
