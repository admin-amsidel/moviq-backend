/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/**
 * A record that belongs to one brand of the company: customers and partners, products, warehouses, vehicles, drivers,
 * bookings, shipments, stock, invoices, payments and bank accounts. Each subclass carries the brand filter.
 */
@Getter
@Setter
@MappedSuperclass
public abstract class BrandedEntity extends BaseEntity {

    @Column(name = "brand_id", nullable = false, updatable = false)
    private UUID brandId;
}
