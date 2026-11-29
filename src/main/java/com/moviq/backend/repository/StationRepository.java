/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.Station;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface StationRepository extends JpaRepository<Station, UUID>, JpaSpecificationExecutor<Station> {

    List<Station> findByActiveTrueOrderByNameAsc();

    boolean existsByCodeIgnoreCaseAndBrandId(String code, UUID brandId);

    long countByBrandId(UUID brandId);
}
