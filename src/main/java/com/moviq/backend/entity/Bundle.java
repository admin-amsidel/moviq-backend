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
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/** Packages moved together under one ID and QR code (BDL-MAIN-2026-000001), with their totals worked out from the packages. */
@Getter
@Setter
@Entity
@Table(name = "bundle")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class Bundle extends BrandedEntity {

    @Column(name = "bundle_code", nullable = false, length = 40, updatable = false)
    private String bundleCode;

    @Column(length = 500)
    private String description;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "supplier_id")
    private UUID supplierId;

    /** Transportation type. */
    @Enumerated(EnumType.STRING)
    @Column(name = "transfer_mode", length = 20)
    private TransferMode transferMode;

    /** Vehicle / unit type (a UNIT_KIND code), optional. */
    @Column(name = "unit_kind", length = 30)
    private String unitKind;

    @Column(name = "package_count", nullable = false)
    private int packageCount;

    @Column(name = "total_weight_kg", nullable = false)
    private BigDecimal totalWeightKg = BigDecimal.ZERO;

    @Column(name = "total_volume_cbm", nullable = false)
    private BigDecimal totalVolumeCbm = BigDecimal.ZERO;

    /** What the person expects (packing, pallets...); empty in the form = the packages' total volume. */
    @Column(name = "expected_volume_cbm", nullable = false)
    private BigDecimal expectedVolumeCbm = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BundleStatus status = BundleStatus.OPEN;

    @Column(name = "booking_id")
    private UUID bookingId;

    /** Remarks. */
    @Column(length = 500)
    private String notes;
}
