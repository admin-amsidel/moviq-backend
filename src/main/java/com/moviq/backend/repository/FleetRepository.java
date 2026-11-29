/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.Fleet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface FleetRepository extends JpaRepository<Fleet, UUID>, JpaSpecificationExecutor<Fleet> {

    List<Fleet> findByActiveTrueOrderByCodeAsc();

    Optional<Fleet> findByTrackingId(String trackingId);

    boolean existsByTrackingIdIgnoreCase(String trackingId);

    long countByUnitKind(String unitKind);
}
