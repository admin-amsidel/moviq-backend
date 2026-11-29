/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.PackageLeg;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PackageLegRepository extends JpaRepository<PackageLeg, UUID> {

    List<PackageLeg> findByPackageIdOrderBySeqAsc(UUID packageId);

    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("delete from PackageLeg l where l.packageId = :packageId")
    void deleteByPackage(@Param("packageId") UUID packageId);
}
