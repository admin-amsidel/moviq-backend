/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.CargoPackage;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CargoPackageRepository extends JpaRepository<CargoPackage, UUID>, JpaSpecificationExecutor<CargoPackage> {

    Optional<CargoPackage> findByPackageCodeIgnoreCase(String packageCode);
}
