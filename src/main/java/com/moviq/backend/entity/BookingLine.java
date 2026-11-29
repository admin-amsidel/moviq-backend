/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/** A package on its own, or a whole bundle, on a booking, with the figures it had when booked. */
@Getter
@Setter
@Entity
@Table(name = "booking_line")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class BookingLine extends BrandedEntity {

    public static final String PACKAGE = "PACKAGE";
    public static final String BUNDLE = "BUNDLE";

    @Column(name = "booking_id", nullable = false, updatable = false)
    private UUID bookingId;

    @Column(name = "line_no", nullable = false)
    private int lineNo;

    /** PACKAGE or BUNDLE. */
    @Column(name = "line_type", nullable = false, length = 10)
    private String lineType;

    @Column(name = "package_id")
    private UUID packageId;

    @Column(name = "bundle_id")
    private UUID bundleId;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(length = 500)
    private String description;

    @Column(name = "package_count", nullable = false)
    private int packageCount = 1;

    @Column(name = "weight_kg", nullable = false)
    private BigDecimal weightKg = BigDecimal.ZERO;

    @Column(name = "volume_cbm", nullable = false)
    private BigDecimal volumeCbm = BigDecimal.ZERO;

    @Column(nullable = false)
    private BigDecimal charge = BigDecimal.ZERO;

    @Column(nullable = false, length = 3)
    private String currency;
}
