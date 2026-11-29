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

/** A position a fleet unit's tracker reported. */
@Getter
@Setter
@Entity
@Table(name = "gps_location")
public class GpsLocation extends BaseEntity {

    @Column(name = "fleet_id", nullable = false)
    private UUID fleetId;

    @Column(name = "device_id")
    private String deviceId;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    private Double speed;
    private Double heading;
    private Double accuracy;
    private Double altitude;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(nullable = false, length = 20)
    private String source;
}
