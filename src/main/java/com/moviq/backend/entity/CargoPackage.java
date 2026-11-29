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
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/**
 * One package (table {@code package}; "Package" would clash with java.lang.Package): what it holds, who sends and
 * receives it, its route and schedule, and its charge, typed in (MANUAL) or from a rate card (AUTO). Its code
 * (PKG-MAIN-2026-000001) is what its QR code and barcode carry.
 */
@Getter
@Setter
@Entity
@Table(name = "package")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class CargoPackage extends BrandedEntity {

    @Column(name = "package_code", nullable = false, length = 40, updatable = false)
    private String packageCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PackageStatus status = PackageStatus.REGISTERED;

    @Column(name = "product_id")
    private UUID productId;

    @Column(name = "product_code", length = 40)
    private String productCode;

    @Column(name = "inventory_id")
    private UUID inventoryId;

    @Column(nullable = false)
    private BigDecimal quantity = BigDecimal.ONE;

    @Column(name = "supplier_id")
    private UUID supplierId;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "consignor_name", length = 150)
    private String consignorName;

    @Column(name = "consignor_address", length = 300)
    private String consignorAddress;

    @Column(name = "consignor_id_no", length = 40)
    private String consignorIdNo;

    @Column(name = "consignee_name", length = 150)
    private String consigneeName;

    @Column(name = "consignee_phone", length = 30)
    private String consigneePhone;

    @Column(name = "consignee_address", length = 300)
    private String consigneeAddress;

    @Column(name = "product_owner", length = 150)
    private String productOwner;

    /** From location (free text: a city, a factory...). */
    @Column(length = 150)
    private String origin;

    /** To location. */
    @Column(length = 150)
    private String destination;

    /** Every type of transfer on the route, comma separated (ROAD,SEA). */
    @Column(name = "transfer_modes", length = 100)
    private String transferModes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Priority priority = Priority.NORMAL;

    @Column(name = "start_station_id")
    private UUID startStationId;

    @Column(name = "destination_station_id")
    private UUID destinationStationId;

    @Column(name = "pickup_at")
    private Instant pickupAt;

    @Column(name = "expected_delivery_at")
    private Instant expectedDeliveryAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "charge_method", nullable = false, length = 10)
    private ChargeMethod chargeMethod = ChargeMethod.MANUAL;

    @Column(name = "pricing_rule_id")
    private UUID pricingRuleId;

    @Column(name = "pricing_rule_name", length = 120)
    private String pricingRuleName;

    /** The type of transfer the automatic charge was worked out for. */
    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_mode", length = 20)
    private TransferMode pricingMode;

    /** Vehicle / unit type (a UNIT_KIND code) the charge was worked out for. */
    @Column(name = "unit_kind", length = 30)
    private String unitKind;

    /** Courier / service provider (a CARRIER partner). */
    @Column(name = "carrier_id")
    private UUID carrierId;

    @Column(length = 500)
    private String description;

    @Column(name = "weight_kg")
    private BigDecimal weightKg;

    @Column(name = "volume_cbm")
    private BigDecimal volumeCbm;

    @Column(name = "weight_charge", nullable = false)
    private BigDecimal weightCharge = BigDecimal.ZERO;

    @Column(name = "volume_charge", nullable = false)
    private BigDecimal volumeCharge = BigDecimal.ZERO;

    @Column(name = "packing_charge", nullable = false)
    private BigDecimal packingCharge = BigDecimal.ZERO;

    @Column(name = "labour_charge", nullable = false)
    private BigDecimal labourCharge = BigDecimal.ZERO;

    @Column(name = "transport_charge", nullable = false)
    private BigDecimal transportCharge = BigDecimal.ZERO;

    /** The rate card's minimum charge lifted the total. */
    @Column(name = "min_charge_applied", nullable = false)
    private boolean minChargeApplied;

    @Column(name = "total_charge", nullable = false)
    private BigDecimal totalCharge = BigDecimal.ZERO;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "bundle_id")
    private UUID bundleId;

    @Column(name = "booking_id")
    private UUID bookingId;

    @Column(length = 500)
    private String notes;

    public Set<TransferMode> modes() {
        if (transferModes == null || transferModes.isBlank()) {
            return EnumSet.noneOf(TransferMode.class);
        }
        return Arrays.stream(transferModes.split(",")).map(String::trim).filter(s -> !s.isEmpty()).map(TransferMode::valueOf)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public void setModes(Collection<TransferMode> modes) {
        this.transferModes = modes == null || modes.isEmpty() ? null : modes.stream().map(Enum::name).distinct().collect(Collectors.joining(","));
    }
}
