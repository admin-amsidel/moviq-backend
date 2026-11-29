/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/** A change of a bundle with its package count and weight afterwards. */
@Getter
@Setter
@Entity
@Table(name = "bundle_history")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class BundleHistory extends BrandedEntity {

    @Column(name = "bundle_id", nullable = false, updatable = false)
    private UUID bundleId;

    @Column(nullable = false, length = 30)
    private String action;

    @Column(length = 1000)
    private String summary;

    @Column(name = "package_count")
    private Integer packageCount;

    @Column(name = "total_weight_kg")
    private BigDecimal totalWeightKg;

    @Column(length = 120)
    private String username;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
}
