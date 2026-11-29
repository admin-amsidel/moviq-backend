/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.BundlePackage;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BundlePackageRepository extends JpaRepository<BundlePackage, UUID> {

    List<BundlePackage> findByBundleIdOrderByCreatedAtAsc(UUID bundleId);

    List<BundlePackage> findByPackageId(UUID packageId);

    List<BundlePackage> findByPackageIdIn(Collection<UUID> packageIds);

    Optional<BundlePackage> findByBundleIdAndPackageId(UUID bundleId, UUID packageId);
}
