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
import java.math.RoundingMode;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/**
 * A rate rule of a brand: for a type of transfer and kind of unit (empty = any) between courier dates, the charge is
 * per kg x weight + per m3 x volume + packing + labour + transport, and at least the minimum charge.
 */
@Getter
@Setter
@Entity
@Table(name = "pricing_rule")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class PricingRule extends BrandedEntity {

    @Column(nullable = false, length = 120)
    private String name;

    /** Empty = any type of transfer. */
    @Enumerated(EnumType.STRING)
    @Column(name = "transfer_mode", length = 20)
    private TransferMode transferMode;

    /** A UNIT_KIND code; empty = any kind of unit. */
    @Column(name = "unit_kind", length = 30)
    private String unitKind;

    /** Courier / service provider (a CARRIER partner); empty = any provider. */
    @Column(name = "carrier_id")
    private java.util.UUID carrierId;

    /** Courier start date the rule applies from (empty = always). */
    @Column(name = "valid_from")
    private LocalDate validFrom;

    /** Courier end date the rule applies until (empty = always). */
    @Column(name = "valid_to")
    private LocalDate validTo;

    @Column(name = "per_kg", nullable = false)
    private BigDecimal perKg = BigDecimal.ZERO;

    @Column(name = "per_cbm", nullable = false)
    private BigDecimal perCbm = BigDecimal.ZERO;

    @Column(name = "packing_charge", nullable = false)
    private BigDecimal packingCharge = BigDecimal.ZERO;

    @Column(name = "labour_charge", nullable = false)
    private BigDecimal labourCharge = BigDecimal.ZERO;

    @Column(name = "transport_charge", nullable = false)
    private BigDecimal transportCharge = BigDecimal.ZERO;

    @Column(name = "min_charge", nullable = false)
    private BigDecimal minCharge = BigDecimal.ZERO;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Column(nullable = false)
    private boolean active = true;

    @Column(length = 500)
    private String notes;

    /** Weight charge = package weight × rate per kg. */
    public BigDecimal weightCharge(BigDecimal weightKg) {
        return perKg.multiply(weightKg == null ? BigDecimal.ZERO : weightKg).setScale(2, RoundingMode.HALF_UP);
    }

    /** Volume charge = package volume × rate per m³. */
    public BigDecimal volumeCharge(BigDecimal volumeCbm) {
        return perCbm.multiply(volumeCbm == null ? BigDecimal.ZERO : volumeCbm).setScale(2, RoundingMode.HALF_UP);
    }

    /** The weight and volume part of the charge. */
    public BigDecimal freight(BigDecimal weightKg, BigDecimal volumeCbm) {
        return weightCharge(weightKg).add(volumeCharge(volumeCbm));
    }

    /** The charge before the minimum: weight + volume + packing + labour + transport. */
    public BigDecimal subtotal(BigDecimal weightKg, BigDecimal volumeCbm) {
        return freight(weightKg, volumeCbm).add(packingCharge).add(labourCharge).add(transportCharge).setScale(2, RoundingMode.HALF_UP);
    }

    /** Total for a package: freight plus the fixed charges, never below the minimum. */
    public BigDecimal total(BigDecimal weightKg, BigDecimal volumeCbm) {
        return subtotal(weightKg, volumeCbm).max(minCharge).setScale(2, RoundingMode.HALF_UP);
    }

    public boolean appliesOn(LocalDate date) {
        return (validFrom == null || !date.isBefore(validFrom)) && (validTo == null || !date.isAfter(validTo));
    }
}
