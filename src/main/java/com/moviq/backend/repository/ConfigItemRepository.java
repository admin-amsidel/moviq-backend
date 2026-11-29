/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.ConfigItem;
import com.moviq.backend.entity.ConfigList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConfigItemRepository extends JpaRepository<ConfigItem, UUID> {

    List<ConfigItem> findByListTypeOrderBySortOrderAscNameAsc(ConfigList listType);

    Optional<ConfigItem> findByListTypeAndCodeIgnoreCase(ConfigList listType, String code);

    boolean existsByListType(ConfigList listType);
}
