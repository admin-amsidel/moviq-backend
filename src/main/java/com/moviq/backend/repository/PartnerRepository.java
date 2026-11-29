/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.Partner;
import com.moviq.backend.entity.PartnerType;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface PartnerRepository extends JpaRepository<Partner, UUID>, JpaSpecificationExecutor<Partner> {

    List<Partner> findByTypeAndActiveTrueOrderByNameAsc(PartnerType type);

    long countByTypeAndActiveTrue(PartnerType type);
}
