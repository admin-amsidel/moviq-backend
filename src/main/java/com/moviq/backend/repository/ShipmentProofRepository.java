/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.ShipmentProof;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShipmentProofRepository extends JpaRepository<ShipmentProof, UUID> {

    /** Without the content (the list on the timeline). */
    @Query("select new com.moviq.backend.repository.ShipmentProofRepository$ProofInfo(p.id, p.eventId, p.fileName, p.contentType, p.sizeBytes, p.createdAt, p.createdBy) from ShipmentProof p where p.shipmentId = :shipmentId order by p.createdAt asc")
    List<ProofInfo> infoFor(@Param("shipmentId") UUID shipmentId);

    record ProofInfo(UUID id, UUID eventId, String fileName, String contentType, int sizeBytes, Instant createdAt, String createdBy) {
    }
}
