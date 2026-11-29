/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.BrandLogo;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BrandLogoRepository extends JpaRepository<BrandLogo, UUID> {

    Optional<BrandLogo> findByBrandId(UUID brandId);
}
