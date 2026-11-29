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
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/** One stage of a package's route: station to station by one type of transfer, with its planned times. */
@Getter
@Setter
@Entity
@Table(name = "package_leg")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class PackageLeg extends BrandedEntity {

    @Column(name = "package_id", nullable = false, updatable = false)
    private UUID packageId;

    @Column(nullable = false)
    private int seq;

    @Column(name = "from_station_id")
    private UUID fromStationId;

    @Column(name = "to_station_id")
    private UUID toStationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "transfer_mode", nullable = false, length = 20)
    private TransferMode transferMode;

    @Column(name = "unit_kind", length = 30)
    private String unitKind;

    @Column(name = "carrier_id")
    private UUID carrierId;

    @Column(name = "planned_departure")
    private Instant plannedDeparture;

    @Column(name = "planned_arrival")
    private Instant plannedArrival;

    @Column(length = 300)
    private String notes;
}
