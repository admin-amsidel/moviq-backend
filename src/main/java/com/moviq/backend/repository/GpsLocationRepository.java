/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.GpsLocation;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GpsLocationRepository extends JpaRepository<GpsLocation, UUID> {

    List<GpsLocation> findByFleetIdAndRecordedAtBetweenOrderByRecordedAtAsc(UUID fleetId, Instant from, Instant to);

    boolean existsByFleetIdAndRecordedAt(UUID fleetId, Instant recordedAt);
}
