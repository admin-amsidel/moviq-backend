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

/**
 * The journey of a confirmed booking (SHP-MAIN-2026-000001, with the booking's tracking ID): its fleet unit and crew,
 * start, current station and status, kept up to date from its station updates.
 */
@Getter
@Setter
@Entity
@Table(name = "shipment")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class Shipment extends BrandedEntity {

    @Column(name = "shipment_number", nullable = false, length = 40, updatable = false)
    private String shipmentNumber;

    @Column(name = "booking_id", nullable = false, updatable = false)
    private UUID bookingId;

    @Column(name = "track_id", nullable = false, length = 20, updatable = false)
    private String trackId;

    @Column(name = "fleet_id")
    private UUID fleetId;

    @Column(name = "crew_id")
    private UUID crewId;

    @Column(name = "start_at")
    private Instant startAt;

    @Column(name = "current_station_id")
    private UUID currentStationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ShipmentStatus status = ShipmentStatus.CREATED;

    @Column(name = "last_update_at")
    private Instant lastUpdateAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(length = 1000)
    private String remarks;
}
