/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.AccessSubject;
import com.moviq.backend.entity.MenuAccess;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MenuAccessRepository extends JpaRepository<MenuAccess, UUID> {

    @Modifying
    @Query("delete from MenuAccess a where a.subjectType = :type and a.subjectKey = :key")
    int deleteSubject(AccessSubject type, String key);

    boolean existsBySubjectType(AccessSubject type);
}
