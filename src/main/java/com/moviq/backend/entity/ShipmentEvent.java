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
 * One station update of a shipment, kept exactly as entered (never changed or removed): the station, arrival and
 * departure, fleet unit and crew, the status it set and remarks. Who and when: created_by and created_at.
 */
@Getter
@Setter
@Entity
@Table(name = "shipment_event")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class ShipmentEvent extends BrandedEntity {

    public static final String MANUAL = "MANUAL";
    public static final String SCAN = "SCAN";
    public static final String SYSTEM = "SYSTEM";

    @Column(name = "shipment_id", updatable = false)
    private UUID shipmentId;

    @Column(name = "booking_id", nullable = false, updatable = false)
    private UUID bookingId;

    @Column(name = "track_id", nullable = false, length = 20, updatable = false)
    private String trackId;

    /** The status the update set. */
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 30, updatable = false)
    private ShipmentStatus status;

    @Column(name = "station_id", updatable = false)
    private UUID stationId;

    @Column(name = "arrival_at", updatable = false)
    private Instant arrivalAt;

    @Column(name = "departure_at", updatable = false)
    private Instant departureAt;

    @Column(name = "fleet_id", updatable = false)
    private UUID fleetId;

    @Column(name = "crew_id", updatable = false)
    private UUID crewId;

    /** When it happened (departure, else arrival, else when entered): the order of the history. */
    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(length = 1000, updatable = false)
    private String remarks;

    @Column(name = "scanned_code", length = 60, updatable = false)
    private String scannedCode;

    /** Who took the shipment, on the update that delivered it. */
    @Column(name = "received_by", length = 150, updatable = false)
    private String receivedBy;

    /** MANUAL, SCAN or SYSTEM. */
    @Column(nullable = false, length = 10, updatable = false)
    private String source = MANUAL;

    @Column(updatable = false)
    private Double latitude;

    @Column(updatable = false)
    private Double longitude;
}
