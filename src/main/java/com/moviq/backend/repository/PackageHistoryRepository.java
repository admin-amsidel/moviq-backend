/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.PackageHistory;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PackageHistoryRepository extends JpaRepository<PackageHistory, UUID> {

    List<PackageHistory> findByPackageIdOrderByOccurredAtDesc(UUID packageId);
}
