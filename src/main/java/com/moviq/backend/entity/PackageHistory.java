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
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/** A change of a package (registered, changed, re-priced, cancelled) with the charge it had afterwards. */
@Getter
@Setter
@Entity
@Table(name = "package_history")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class PackageHistory extends BrandedEntity {

    @Column(name = "package_id", nullable = false, updatable = false)
    private UUID packageId;

    @Column(nullable = false, length = 30)
    private String action;

    @Column(length = 1000)
    private String summary;

    @Enumerated(EnumType.STRING)
    @Column(name = "charge_method", length = 10)
    private ChargeMethod chargeMethod;

    @Column(name = "pricing_rule_name", length = 120)
    private String pricingRuleName;

    @Column(name = "total_charge")
    private BigDecimal totalCharge;

    @Column(length = 3)
    private String currency;

    @Column(length = 120)
    private String username;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
}
