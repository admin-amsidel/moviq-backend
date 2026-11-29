/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * One checkpoint given to a user category or a person, in one company: a checkpoint number (that menu and its sub-menus)
 * or "*" (every menu). A person with rows of their own gets exactly those; anyone else gets their category's.
 * Owners always have everything.
 */
@Getter
@Setter
@Entity
@Table(name = "menu_access")
public class MenuAccess extends BaseEntity {

    public static final String ALL = "*";

    @Enumerated(EnumType.STRING)
    @Column(name = "subject_type", nullable = false, length = 20)
    private AccessSubject subjectType;

    /** The role name (ROLE) or the user's id (USER). */
    @Column(name = "subject_key", nullable = false, length = 40)
    private String subjectKey;

    /** A checkpoint number, or "*" for every menu. */
    @Column(nullable = false, length = 10)
    private String checkpoint;

    public static MenuAccess of(AccessSubject type, String key, String checkpoint) {
        MenuAccess a = new MenuAccess();
        a.setSubjectType(type);
        a.setSubjectKey(key);
        a.setCheckpoint(checkpoint);
        return a;
    }
}
