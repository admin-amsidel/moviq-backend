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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/** A crew member: driver, captain, pilot, loco pilot... with licence, health and the fleet unit they work on. */
@Getter
@Setter
@Entity
@Table(name = "crew")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class Crew extends BrandedEntity {

    @Column(nullable = false, updatable = false, length = 30)
    private String code;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(length = 30)
    private String phone;

    @Column(length = 120)
    private String email;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @Column(name = "crew_role", nullable = false, length = 20)
    private CrewRole crewRole = CrewRole.DRIVER;

    /** Licence or certificate number. */
    @Column(name = "license_no", length = 60)
    private String licenseNo;

    @Column(name = "license_from")
    private LocalDate licenseFrom;

    @Column(name = "license_expiry")
    private LocalDate licenseExpiry;

    @Enumerated(EnumType.STRING)
    @Column(name = "health_status", nullable = false, length = 20)
    private HealthStatus healthStatus = HealthStatus.FIT;

    @Column(name = "last_checkup_date")
    private LocalDate lastCheckupDate;

    /** The kind of fleet unit they are qualified for (UNIT_KIND code). */
    @Column(name = "fleet_kind", length = 30)
    private String fleetKind;

    @Column(name = "fleet_id")
    private UUID fleetId;

    @Column(name = "experience_years")
    private BigDecimal experienceYears;

    @Column(name = "joined_date")
    private LocalDate joinedDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CrewStatus status = CrewStatus.AVAILABLE;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "user_id")
    private UUID userId;

    @Column(length = 1000)
    private String remarks;
}
