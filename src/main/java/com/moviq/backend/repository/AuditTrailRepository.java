/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.AuditTrail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface AuditTrailRepository extends JpaRepository<AuditTrail, Long>, JpaSpecificationExecutor<AuditTrail> {

    @Query("select distinct a.tableName from AuditTrail a where a.companyId = ?1 order by a.tableName")
    List<String> tables(UUID companyId);

    @Query("select distinct a.username from AuditTrail a where a.companyId = ?1 order by a.username")
    List<String> users(UUID companyId);
}
