/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.Role;
import com.moviq.backend.entity.AppUser;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AppUserRepository extends JpaRepository<AppUser, UUID>, JpaSpecificationExecutor<AppUser> {

    Optional<AppUser> findByUsernameIgnoreCase(String username);

    boolean existsByUsernameIgnoreCase(String username);

    Optional<AppUser> findByIdAndCompanyId(UUID id, UUID companyId);

    List<AppUser> findByCompanyIdAndRoleAndActiveTrue(UUID companyId, Role role);

    List<AppUser> findByCompanyIdAndActiveTrue(UUID companyId);

    long countByCompanyIdAndBrandId(UUID companyId, UUID brandId);

    List<AppUser> findByCompanyIdAndPartnerIdAndActiveTrue(UUID companyId, UUID partnerId);
}
