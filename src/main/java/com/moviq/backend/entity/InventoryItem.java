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

/** A product held in a warehouse, by stock keeping unit, with its quantity and unit details. */
@Getter
@Setter
@Entity
@Table(name = "inventory_item")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class InventoryItem extends BrandedEntity {

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    /** Stock keeping unit. */
    @Column(nullable = false, length = 60)
    private String sku;

    /** Unit of measure: PCS, BOX, CTN, BAG, PLT, KG, LTR... */
    @Column(nullable = false, length = 10)
    private String uom;

    @Column(nullable = false)
    private BigDecimal quantity = BigDecimal.ZERO;

    /** Per unit. */
    @Column(name = "weight_kg")
    private BigDecimal weightKg;

    /** Per unit. */
    @Column(name = "volume_cbm")
    private BigDecimal volumeCbm;

    @Column(name = "unit_price")
    private BigDecimal unitPrice;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "reorder_level")
    private BigDecimal reorderLevel;

    @Column(name = "last_restocked_at")
    private Instant lastRestockedAt;

    @Column(nullable = false)
    private boolean active = true;
}
