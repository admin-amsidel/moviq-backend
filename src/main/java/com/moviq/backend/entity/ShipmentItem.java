/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/** A package or bundle scanned at a station for a shipment update. */
@Getter
@Setter
@Entity
@Table(name = "shipment_item")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class ShipmentItem extends BrandedEntity {

    @Column(name = "shipment_id", updatable = false)
    private UUID shipmentId;

    @Column(name = "booking_id", nullable = false, updatable = false)
    private UUID bookingId;

    @Column(name = "event_id", updatable = false)
    private UUID eventId;

    /** PACKAGE or BUNDLE. */
    @Column(name = "item_type", nullable = false, length = 20, updatable = false)
    private String itemType;

    @Column(name = "item_code", nullable = false, length = 60, updatable = false)
    private String itemCode;

    @Column(length = 300, updatable = false)
    private String description;

    @Column(name = "station_id", updatable = false)
    private UUID stationId;

    @Column(name = "scanned_at", nullable = false, updatable = false)
    private Instant scannedAt;
}
