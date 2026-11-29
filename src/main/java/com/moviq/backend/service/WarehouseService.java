/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.Option;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.WarehouseDtos.WarehouseDto;
import com.moviq.backend.dto.WarehouseDtos.WarehouseRequest;
import com.moviq.backend.entity.Station;
import com.moviq.backend.entity.Warehouse;
import com.moviq.backend.entity.WarehouseType;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.StationRepository;
import com.moviq.backend.repository.WarehouseRepository;
import com.moviq.backend.util.Specs;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A brand's warehouses, each tied to the station it is on the routes as. */
@Service
@RequiredArgsConstructor
public class WarehouseService {

    private final WarehouseRepository warehouses;
    private final StationRepository stations;
    private final BrandAccess brands;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<WarehouseDto> list(String q, WarehouseType type, Boolean active, Pageable pageable) {
        Page<Warehouse> page = warehouses.findAll(Specs.<Warehouse>textSearch(q, "code", "name", "city", "country", "managerName")
                .and(Specs.eq("warehouseType", type)).and(Specs.eq("active", active)), pageable);
        Map<UUID, String> codes = stationCodes(page.getContent().stream().map(Warehouse::getStationId).toList());
        return PageResponse.of(page, w -> WarehouseDto.from(w, codes.get(w.getStationId())));
    }

    @Transactional(readOnly = true)
    public List<Option> options() {
        return warehouses.findByActiveTrueOrderByNameAsc().stream().map(w -> new Option(w.getId(), w.getCode(), w.getName())).toList();
    }

    @Transactional(readOnly = true)
    public WarehouseDto get(UUID id) {
        Warehouse w = load(id);
        return WarehouseDto.from(w, stationCodes(java.util.Collections.singletonList(w.getStationId())).get(w.getStationId()));
    }

    @Transactional
    public WarehouseDto save(UUID id, WarehouseRequest req) {
        Warehouse w = id == null ? new Warehouse() : load(id);
        if (id == null) {
            w.setBrandId(brands.brandFor(req.brandId()));
        }
        String code = req.code().trim().toUpperCase(Locale.ROOT);
        if ((id == null || !code.equalsIgnoreCase(w.getCode())) && warehouses.existsByCodeIgnoreCaseAndBrandId(code, w.getBrandId())) {
            throw ApiException.conflict("Warehouse " + code + " already exists in this brand");
        }
        if (req.stationId() != null) {
            Station s = stations.findById(req.stationId()).orElseThrow(() -> ApiException.badRequest("Station not found"));
            brands.same(w.getBrandId(), s.getBrandId(), "The station");
        }
        w.setCode(code);
        w.setName(req.name().trim());
        w.setWarehouseType(req.warehouseType() == null ? WarehouseType.GENERAL : req.warehouseType());
        w.setAddress(blank(req.address()));
        w.setCity(blank(req.city()));
        w.setCountry(blank(req.country()));
        w.setStationId(req.stationId());
        w.setCapacityM2(req.capacityM2());
        w.setManagerName(blank(req.managerName()));
        w.setPhone(blank(req.phone()));
        w.setActive(req.active() == null || req.active());
        Warehouse saved = warehouses.save(w);
        audit.record(id == null ? "WAREHOUSE_ADDED" : "WAREHOUSE_CHANGED", "Warehouse", saved.getId(), saved.getCode());
        return WarehouseDto.from(saved, stationCodes(java.util.Collections.singletonList(saved.getStationId())).get(saved.getStationId()));
    }

    public Warehouse load(UUID id) {
        return warehouses.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Warehouse", id));
    }

    private Map<UUID, String> stationCodes(List<UUID> ids) {
        return stations.findAllById(ids.stream().filter(java.util.Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(Station::getId, Station::getCode, (a, b) -> a));
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
