/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * A person who can sign in. Not tenant-filtered by Hibernate because sign-in must find the user before the
 * company is known; services scope every admin query by {@code companyId} explicitly.
 */
@Getter
@Setter
@Entity
@Table(name = "app_user")
@EntityListeners(AuditingEntityListener.class)
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "company_id", nullable = false, updatable = false)
    private UUID companyId;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    private String email;
    private String phone;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    /** Owner, admin, employee, customer, agent or driver: what they are; menus come from menu access. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.EMPLOYEE;

    /** The brand they work in; null = every brand (owners always see every brand). */
    @Column(name = "brand_id")
    private UUID brandId;

    /** For CUSTOMER / AGENT users: the partner record they act for. */
    @Column(name = "partner_id")
    private UUID partnerId;

    /** For DRIVER users: the crew record they are. */
    @Column(name = "crew_id")
    private UUID crewId;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private boolean locked;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private Instant updatedAt;

    @Version
    private long version;
}
