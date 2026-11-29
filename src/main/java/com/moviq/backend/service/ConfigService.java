/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.ConfigDtos.CodeOption;
import com.moviq.backend.dto.ConfigDtos.ConfigItemDto;
import com.moviq.backend.dto.ConfigDtos.ConfigItemRequest;
import com.moviq.backend.entity.ConfigItem;
import com.moviq.backend.entity.ConfigList;
import com.moviq.backend.entity.Role;
import com.moviq.backend.entity.TransportClass;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.BusinessRuleException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.ConfigItemRepository;
import com.moviq.backend.repository.FleetRepository;
import com.moviq.backend.repository.ProductRepository;
import com.moviq.backend.security.BrandContext;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.security.TenantContext;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The lists the owner configures: kinds of fleet unit (each Air, Sea or Land, with an average speed for travel plans)
 * and kinds of cargo (with hazard flags). An entry is for every brand or for one brand. Owners change company-wide
 * entries; an admin changes the entries of the brand they run. Entries in use are switched off rather than deleted.
 */
@Service
@RequiredArgsConstructor
public class ConfigService {

    private final ConfigItemRepository items;
    private final FleetRepository fleet;
    private final ProductRepository products;
    private final BrandAccess brands;
    private final AuditService audit;
    private final TransactionTemplate tx;

    /** The entries I see: company-wide ones and those of the brand(s) I work with. */
    @Transactional(readOnly = true)
    public List<ConfigItemDto> list(ConfigList list) {
        return visible(list, null, false).stream().map(c -> ConfigItemDto.from(c, uses(c))).toList();
    }

    /** Active entries for pick lists; with a brand, company-wide entries plus that brand's. */
    @Transactional(readOnly = true)
    public List<CodeOption> options(ConfigList list, UUID brandId) {
        return visible(list, brandId, true).stream().map(CodeOption::from).toList();
    }

    /** All entries of a list by code (names for labels). */
    @Transactional(readOnly = true)
    public Map<String, ConfigItem> byCode(ConfigList list) {
        return items.findByListTypeOrderBySortOrderAscNameAsc(list).stream()
                .collect(Collectors.toMap(c -> c.getCode().toUpperCase(Locale.ROOT), Function.identity(), (a, b) -> a));
    }

    /** An active entry a record of this brand may use; 400 otherwise. */
    @Transactional(readOnly = true)
    public ConfigItem require(ConfigList list, String code, UUID brandId) {
        ConfigItem c = items.findByListTypeAndCodeIgnoreCase(list, code == null ? "" : code.trim())
                .orElseThrow(() -> ApiException.badRequest("Unknown " + label(list) + ": " + code));
        if (!c.isActive()) {
            throw ApiException.badRequest(label(list) + " " + c.getName() + " is switched off");
        }
        if (c.getBrandId() != null && !c.getBrandId().equals(brandId)) {
            throw ApiException.badRequest(label(list) + " " + c.getName() + " belongs to another brand");
        }
        return c;
    }

    @Transactional
    public ConfigItemDto save(ConfigList list, UUID id, ConfigItemRequest req) {
        CurrentUser me = CurrentUser.get();
        ConfigItem c = id == null ? new ConfigItem() : load(id, list);
        if (id != null) {
            mayChange(me, c.getBrandId());
        }
        UUID brand = req.brandId();
        mayChange(me, brand);
        String code = req.code().trim().toUpperCase(Locale.ROOT);
        if ((id == null || !code.equalsIgnoreCase(c.getCode())) && items.findByListTypeAndCodeIgnoreCase(list, code).isPresent()) {
            throw ApiException.conflict(label(list) + " " + code + " already exists");
        }
        if (id != null && !code.equalsIgnoreCase(c.getCode()) && uses(c) > 0) {
            throw new BusinessRuleException("IN_USE", "The code of " + c.getName() + " cannot change while it is in use");
        }
        if (list == ConfigList.UNIT_KIND && req.transportClass() == null) {
            throw ApiException.badRequest("Choose whether this kind of unit travels by air, sea or land");
        }
        c.setListType(list);
        c.setCode(code);
        c.setName(req.name().trim());
        c.setGroupName(blank(req.groupName()));
        c.setTransportClass(list == ConfigList.UNIT_KIND ? req.transportClass() : null);
        c.setAvgSpeedKmh(list == ConfigList.UNIT_KIND ? req.avgSpeedKmh() : null);
        c.setFlags(list == ConfigList.CARGO_KIND ? flags(req.flags()) : null);
        c.setIcon(blank(req.icon()));
        c.setSortOrder(req.sortOrder() == null ? c.getSortOrder() : req.sortOrder());
        c.setActive(req.active() == null || req.active());
        c.setBrandId(brand);
        ConfigItem saved = items.save(c);
        audit.record(id == null ? "CONFIG_ADDED" : "CONFIG_CHANGED", "Config", saved.getId(), list + " " + saved.getCode());
        return ConfigItemDto.from(saved, uses(saved));
    }

    /** Deletes an entry nothing uses; one in use must be switched off instead. */
    @Transactional
    public void delete(ConfigList list, UUID id) {
        ConfigItem c = load(id, list);
        mayChange(CurrentUser.get(), c.getBrandId());
        long n = uses(c);
        if (n > 0) {
            throw new BusinessRuleException("IN_USE", c.getName() + " is used by " + n + (list == ConfigList.UNIT_KIND ? " fleet unit(s)" : " product(s)")
                    + "; switch it off instead");
        }
        items.delete(c);
        audit.record("CONFIG_DELETED", "Config", id, list + " " + c.getCode());
    }

    /** The starting lists of a new company (and of companies that had none yet). */
    public void seedDefaults(UUID companyId) {
        TenantContext.runAs(companyId, () -> tx.executeWithoutResult(status -> {
            if (!items.existsByListType(ConfigList.UNIT_KIND)) {
                int order = 0;
                for (Object[] u : UNIT_KINDS) {
                    ConfigItem c = new ConfigItem();
                    c.setListType(ConfigList.UNIT_KIND);
                    c.setCode((String) u[0]);
                    c.setName((String) u[1]);
                    c.setGroupName((String) u[2]);
                    c.setTransportClass((TransportClass) u[3]);
                    c.setAvgSpeedKmh((Integer) u[4]);
                    c.setIcon((String) u[5]);
                    c.setSortOrder(order++);
                    items.save(c);
                }
            }
            if (!items.existsByListType(ConfigList.CARGO_KIND)) {
                int order = 0;
                for (String[] k : CARGO_KINDS) {
                    ConfigItem c = new ConfigItem();
                    c.setListType(ConfigList.CARGO_KIND);
                    c.setCode(k[0]);
                    c.setName(k[1]);
                    c.setGroupName(k[2]);
                    c.setFlags(k[3].isEmpty() ? null : k[3]);
                    c.setSortOrder(order++);
                    items.save(c);
                }
            }
        }));
    }

    // ---- helpers ----

    private List<ConfigItem> visible(ConfigList list, UUID brandId, boolean activeOnly) {
        UUID scope = brandId != null ? brandId : BrandContext.filterValue();
        return items.findByListTypeOrderBySortOrderAscNameAsc(list).stream()
                .filter(c -> !activeOnly || c.isActive())
                .filter(c -> c.getBrandId() == null || BrandContext.ALL.equals(scope) || c.getBrandId().equals(scope))
                .toList();
    }

    /** Company-wide entries: owners only. A brand's entries: owners, all-brands admins and that brand's admin. */
    private void mayChange(CurrentUser me, UUID brandId) {
        if (me.role() != Role.OWNER && me.role() != Role.ADMIN) {
            throw ApiException.forbidden("Only owners and admins change these lists");
        }
        if (brandId == null) {
            if (me.role() != Role.OWNER) {
                throw ApiException.forbidden("Only an owner changes entries for every brand; choose your brand");
            }
            return;
        }
        brands.requireManager(me, brandId);
        brands.brand(brandId);
    }

    private long uses(ConfigItem c) {
        return c.getListType() == ConfigList.UNIT_KIND ? fleet.countByUnitKind(c.getCode()) : products.countByCargoKind(c.getCode());
    }

    private ConfigItem load(UUID id, ConfigList list) {
        ConfigItem c = items.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Entry", id));
        if (c.getListType() != list) {
            throw ResourceNotFoundException.of("Entry", id);
        }
        UUID scope = BrandContext.filterValue();
        if (c.getBrandId() != null && !BrandContext.ALL.equals(scope) && !c.getBrandId().equals(scope)) {
            throw ResourceNotFoundException.of("Entry", id);
        }
        return c;
    }

    private static String flags(List<String> flags) {
        if (flags == null || flags.isEmpty()) {
            return null;
        }
        List<String> clean = flags.stream().filter(Objects::nonNull).map(f -> f.trim().toUpperCase(Locale.ROOT)).distinct().toList();
        for (String f : clean) {
            if (!ConfigItem.CARGO_FLAGS.contains(f)) {
                throw ApiException.badRequest("Unknown flag " + f);
            }
        }
        return String.join(",", clean);
    }

    private static String label(ConfigList list) {
        return list == ConfigList.UNIT_KIND ? "Kind of unit" : "Kind of cargo";
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** code, name, group, class, km/h, icon (the codes match the fleet units already in the database). */
    private static final Object[][] UNIT_KINDS = {
        {"TRUCK", "Truck", "Road", TransportClass.LAND, 50, "pi-truck"},
        {"CONTAINER_TRUCK", "Container truck", "Road", TransportClass.LAND, 45, "pi-truck"},
        {"TRAILER", "Trailer", "Road", TransportClass.LAND, 45, "pi-truck"},
        {"VAN", "Van", "Road", TransportClass.LAND, 55, "pi-car"},
        {"PICKUP", "Pickup", "Road", TransportClass.LAND, 55, "pi-car"},
        {"REEFER", "Reefer truck", "Road", TransportClass.LAND, 45, "pi-truck"},
        {"CAR", "Car", "Road", TransportClass.LAND, 60, "pi-car"},
        {"BUS", "Bus", "Road", TransportClass.LAND, 50, "pi-car"},
        {"BIKE", "Bike", "Road", TransportClass.LAND, 35, "pi-bolt"},
        {"FREIGHT_TRAIN", "Freight train", "Rail", TransportClass.LAND, 40, "pi-arrows-h"},
        {"CONTAINER_TRAIN", "Container train", "Rail", TransportClass.LAND, 45, "pi-arrows-h"},
        {"RAIL_WAGON", "Rail wagon", "Rail", TransportClass.LAND, 40, "pi-arrows-h"},
        {"CONTAINER_SHIP", "Container ship", "Sea", TransportClass.SEA, 30, "pi-compass"},
        {"FEEDER_VESSEL", "Feeder vessel", "Sea", TransportClass.SEA, 28, "pi-compass"},
        {"BULK_CARRIER", "Bulk carrier", "Sea", TransportClass.SEA, 25, "pi-compass"},
        {"TANKER", "Tanker", "Sea", TransportClass.SEA, 25, "pi-compass"},
        {"RORO_VESSEL", "RoRo vessel", "Sea", TransportClass.SEA, 32, "pi-compass"},
        {"BARGE", "Barge", "Inland water", TransportClass.SEA, 12, "pi-compass"},
        {"BOAT", "Boat", "Inland water", TransportClass.SEA, 20, "pi-compass"},
        {"TUGBOAT", "Tugboat", "Inland water", TransportClass.SEA, 15, "pi-compass"},
        {"CARGO_AIRCRAFT", "Cargo aircraft", "Air", TransportClass.AIR, 780, "pi-send"},
        {"PASSENGER_AIRCRAFT", "Passenger aircraft (belly cargo)", "Air", TransportClass.AIR, 800, "pi-send"},
        {"CHARTER_AIRCRAFT", "Charter aircraft", "Air", TransportClass.AIR, 700, "pi-send"},
        {"DRONE", "Cargo drone", "Air", TransportClass.AIR, 80, "pi-send"},
    };

    /** code, name, group, flags. */
    private static final String[][] CARGO_KINDS = {
        {"GENERAL", "General cargo", "General", ""},
        {"DOCUMENTS", "Documents", "General", ""},
        {"ELECTRONICS", "Electronics", "Special handling", "FRAGILE,VALUABLE"},
        {"FRAGILE", "Fragile / breakable", "Special handling", "FRAGILE"},
        {"VALUABLES", "Valuables", "Special handling", "VALUABLE"},
        {"PERISHABLE", "Perishable food", "Special handling", "PERISHABLE,TEMPERATURE"},
        {"PHARMA", "Pharmaceuticals", "Special handling", "TEMPERATURE,VALUABLE"},
        {"LIVE_ANIMALS", "Live animals", "Special handling", "LIVE,PERISHABLE"},
        {"POWDER", "Powder / bulk solids", "Special handling", "POWDER"},
        {"LIQUID", "Liquid (non-hazardous)", "Special handling", "LIQUID"},
        {"METAL", "Metal / steel", "Heavy", "METAL"},
        {"OVERSIZED", "Oversized / project cargo", "Heavy", "OVERSIZED"},
        {"OIL", "Oil / lubricants", "Dangerous goods", "OIL,LIQUID,FLAMMABLE"},
        {"FLAMMABLE_LIQUID", "Flammable liquid (class 3)", "Dangerous goods", "FLAMMABLE,LIQUID"},
        {"EXPLOSIVE", "Explosives (class 1)", "Dangerous goods", "EXPLOSIVE"},
        {"CHEMICAL", "Chemicals / corrosive (class 8)", "Dangerous goods", "CHEMICAL,CORROSIVE"},
        {"TOXIC", "Toxic (class 6)", "Dangerous goods", "TOXIC"},
    };
}
