/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.ShipmentEvent;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ShipmentEventRepository extends JpaRepository<ShipmentEvent, UUID>, JpaSpecificationExecutor<ShipmentEvent> {

    List<ShipmentEvent> findByShipmentIdOrderByOccurredAtAscCreatedAtAsc(UUID shipmentId);
}
