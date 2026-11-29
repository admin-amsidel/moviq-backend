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

@Getter
@Setter
@Entity
@Table(name = "warehouse")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class Warehouse extends BrandedEntity {

    @Column(nullable = false, length = 20)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "warehouse_type", nullable = false, length = 20)
    private WarehouseType warehouseType = WarehouseType.GENERAL;

    /** Location: street address. */
    @Column(length = 300)
    private String address;

    @Column(length = 80)
    private String city;

    @Column(length = 80)
    private String country;

    /** The station it is on the routes as. */
    @Column(name = "station_id")
    private UUID stationId;

    @Column(name = "capacity_m2")
    private BigDecimal capacityM2;

    @Column(name = "manager_name", length = 120)
    private String managerName;

    @Column(length = 30)
    private String phone;

    @Column(nullable = false)
    private boolean active = true;
}
