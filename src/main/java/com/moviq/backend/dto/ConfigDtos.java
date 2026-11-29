/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.entity.ConfigItem;
import com.moviq.backend.entity.ConfigList;
import com.moviq.backend.entity.TransportClass;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** The owner's lists: kinds of fleet unit and kinds of cargo. */
public final class ConfigDtos {

    private ConfigDtos() {
    }

    public record ConfigItemDto(UUID id, ConfigList listType, String code, String name, String groupName, TransportClass transportClass,
            List<String> flags, Integer avgSpeedKmh, String icon, int sortOrder, boolean active, UUID brandId, long uses) {

        public static ConfigItemDto from(ConfigItem c, long uses) {
            return new ConfigItemDto(c.getId(), c.getListType(), c.getCode(), c.getName(), c.getGroupName(), c.getTransportClass(),
                    List.copyOf(c.flagSet()), c.getAvgSpeedKmh(), c.getIcon(), c.getSortOrder(), c.isActive(), c.getBrandId(), uses);
        }
    }

    public record ConfigItemRequest(
            @NotBlank @Size(max = 30) @Pattern(regexp = "[A-Za-z0-9_]+", message = "letters, digits and _ only") String code,
            @NotBlank @Size(max = 80) String name,
            @Size(max = 40) String groupName,
            TransportClass transportClass,
            List<String> flags,
            @Min(1) @Max(1200) Integer avgSpeedKmh,
            @Size(max = 40) String icon,
            Integer sortOrder,
            Boolean active,
            /** Empty = every brand (owners only). */
            UUID brandId) {
    }

    /** A pick-list entry whose value is the code. */
    public record CodeOption(String id, String code, String label, String group, TransportClass transportClass, List<String> flags) {

        public static CodeOption from(ConfigItem c) {
            return new CodeOption(c.getCode(), c.getCode(), c.getName(), c.getGroupName(), c.getTransportClass(), List.copyOf(c.flagSet()));
        }
    }
}
