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
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/**
 * A fleet unit of any kind: ship, truck, car, aircraft, train, bike... Its kind comes from the owner's list (UNIT_KIND),
 * which says whether it travels by air, sea or land. The tracking id is its GPS / AIS tracker.
 */
@Getter
@Setter
@Entity
@Table(name = "fleet")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class Fleet extends BrandedEntity {

    /** The unique identifier, e.g. FLT-MAIN-0001. */
    @Column(nullable = false, updatable = false, length = 30)
    private String code;

    @Column(name = "unit_kind", nullable = false, length = 30)
    private String unitKind;

    @Enumerated(EnumType.STRING)
    @Column(name = "transport_class", nullable = false, length = 10)
    private TransportClass transportClass;

    @Column(length = 120)
    private String name;

    /** Registration number, IMO number, tail number, train number... */
    @Column(name = "registration_no", length = 40)
    private String registrationNo;

    /** The GPS / AIS / ADS-B tracker's id. */
    @Column(name = "tracking_id", length = 60)
    private String trackingId;

    @Column(name = "device_token_hash", length = 64)
    private String deviceTokenHash;

    @Column(name = "capacity_weight")
    private BigDecimal capacityWeight;

    @Enumerated(EnumType.STRING)
    @Column(name = "weight_unit", nullable = false, length = 5)
    private WeightUnit weightUnit = WeightUnit.KG;

    /** The capacity in kg whatever unit it was given in. */
    @Column(name = "capacity_kg")
    private BigDecimal capacityKg;

    @Column(name = "capacity_cbm")
    private BigDecimal capacityCbm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FleetStatus status = FleetStatus.AVAILABLE;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "insurance_no", length = 60)
    private String insuranceNo;

    @Column(name = "insurance_valid_until")
    private LocalDate insuranceValidUntil;

    @Column(name = "registration_date")
    private LocalDate registrationDate;

    /** Taxi / goods carriage permit. */
    @Column(name = "permit_no", length = 60)
    private String permitNo;

    /** Contact person's or owner's phone. */
    @Column(name = "contact_phone", length = 30)
    private String contactPhone;

    @Column(length = 1000)
    private String remarks;

    @Column(name = "last_latitude")
    private Double lastLatitude;

    @Column(name = "last_longitude")
    private Double lastLongitude;

    @Column(name = "last_speed")
    private Double lastSpeed;

    @Column(name = "last_heading")
    private Double lastHeading;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;
}
