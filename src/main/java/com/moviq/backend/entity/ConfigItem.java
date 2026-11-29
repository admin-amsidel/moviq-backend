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
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.Setter;

/**
 * One entry of a configurable list (a kind of fleet unit or a kind of cargo), for every brand (brandId null) or for one
 * brand only. Managed by owners (company-wide entries) and brand admins (their brand's entries).
 */
@Getter
@Setter
@Entity
@Table(name = "config_item")
public class ConfigItem extends BaseEntity {

    /** Hazard and handling flags a kind of cargo can carry. */
    public static final Set<String> CARGO_FLAGS = Set.of("EXPLOSIVE", "FLAMMABLE", "FRAGILE", "LIQUID", "POWDER", "LIVE",
            "PERISHABLE", "METAL", "OIL", "CHEMICAL", "CORROSIVE", "TOXIC", "RADIOACTIVE", "TEMPERATURE", "VALUABLE", "OVERSIZED");

    /** Null = every brand. */
    @Column(name = "brand_id")
    private UUID brandId;

    @Enumerated(EnumType.STRING)
    @Column(name = "list_type", nullable = false, length = 20)
    private ConfigList listType;

    @Column(nullable = false, length = 30)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    /** Unit kinds: Road, Rail, Inland water, Sea, Air. Cargo kinds: a family such as Dangerous goods. */
    @Column(name = "group_name", length = 40)
    private String groupName;

    /** Unit kinds only. */
    @Enumerated(EnumType.STRING)
    @Column(name = "transport_class", length = 10)
    private TransportClass transportClass;

    /** Cargo kinds: comma-separated CARGO_FLAGS. */
    @Column(length = 200)
    private String flags;

    /** Unit kinds: average speed for the approximate travel plan. */
    @Column(name = "avg_speed_kmh")
    private Integer avgSpeedKmh;

    @Column(length = 40)
    private String icon;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active = true;

    public Set<String> flagSet() {
        if (flags == null || flags.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(flags.split(",")).map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public int speedKmh() {
        return avgSpeedKmh != null && avgSpeedKmh > 0 ? avgSpeedKmh : (transportClass == null ? TransportClass.LAND : transportClass).defaultSpeedKmh();
    }
}
