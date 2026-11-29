/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.config.AppProperties;
import com.moviq.backend.dto.Option;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.TransferDtos.FleetDto;
import com.moviq.backend.dto.TransferDtos.FleetRequest;
import com.moviq.backend.dto.TransferDtos.TrackerToken;
import com.moviq.backend.entity.ConfigItem;
import com.moviq.backend.entity.ConfigList;
import com.moviq.backend.entity.Fleet;
import com.moviq.backend.entity.FleetStatus;
import com.moviq.backend.entity.TransportClass;
import com.moviq.backend.entity.WeightUnit;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.BusinessRuleException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.FleetRepository;
import com.moviq.backend.util.Hashing;
import com.moviq.backend.util.Specs;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The fleet of every kind: ship, truck, car, aircraft, train, bike... with identifiers, tracker, capacity and papers. */
@Service
@RequiredArgsConstructor
public class FleetService {

    private final FleetRepository fleet;
    private final ConfigService config;
    private final NumberSequenceService sequences;
    private final BrandAccess brands;
    private final AuditService audit;
    private final AppProperties props;

    @Transactional(readOnly = true)
    public PageResponse<FleetDto> list(String q, TransportClass transportClass, String unitKind, FleetStatus status, Boolean active, Pageable pageable) {
        Specification<Fleet> spec = Specs.<Fleet>textSearch(q, "code", "name", "registrationNo", "trackingId", "contactPhone")
                .and(Specs.eq("transportClass", transportClass)).and(Specs.eq("unitKind", unitKind))
                .and(Specs.eq("status", status)).and(Specs.eq("active", active));
        Map<String, ConfigItem> kinds = kinds();
        return PageResponse.of(fleet.findAll(spec, pageable), f -> toDto(f, kinds));
    }

    @Transactional(readOnly = true)
    public List<Option> options(TransportClass transportClass) {
        Map<String, ConfigItem> kinds = kinds();
        return fleet.findByActiveTrueOrderByCodeAsc().stream()
                .filter(f -> transportClass == null || f.getTransportClass() == transportClass)
                .map(f -> new Option(f.getId(), f.getCode(), label(f, kinds))).toList();
    }

    @Transactional(readOnly = true)
    public FleetDto get(UUID id) {
        return toDto(load(id), kinds());
    }

    @Transactional
    public FleetDto save(UUID id, FleetRequest req) {
        Fleet f = id == null ? new Fleet() : load(id);
        if (id == null) {
            f.setBrandId(brands.brandFor(req.brandId()));
            f.setCode(req.code() == null || req.code().isBlank() ? sequences.next("FLT", brands.code(f.getBrandId()))
                    : req.code().trim().toUpperCase(Locale.ROOT));
        }
        ConfigItem kind = config.require(ConfigList.UNIT_KIND, req.unitKind(), f.getBrandId());
        String tracking = req.trackingId() == null || req.trackingId().isBlank() ? null : req.trackingId().trim();
        if (tracking != null && !tracking.equalsIgnoreCase(f.getTrackingId()) && fleet.existsByTrackingIdIgnoreCase(tracking)) {
            throw ApiException.conflict("Tracking id " + tracking + " is already on another unit");
        }
        if (tracking == null || !tracking.equalsIgnoreCase(f.getTrackingId())) {
            f.setDeviceTokenHash(null);
        }
        f.setUnitKind(kind.getCode());
        f.setTransportClass(kind.getTransportClass());
        f.setName(blank(req.name()));
        f.setRegistrationNo(req.registrationNo() == null ? null : blank(req.registrationNo().toUpperCase(Locale.ROOT)));
        f.setTrackingId(tracking);
        f.setWeightUnit(req.weightUnit() == null ? WeightUnit.KG : req.weightUnit());
        f.setCapacityWeight(req.capacityWeight());
        f.setCapacityKg(f.getWeightUnit().toKg(req.capacityWeight()));
        f.setCapacityCbm(req.capacityCbm());
        if (req.status() != null) {
            f.setStatus(req.status());
        }
        f.setActive(req.active() == null || req.active());
        f.setInsuranceNo(blank(req.insuranceNo()));
        f.setInsuranceValidUntil(req.insuranceValidUntil());
        f.setRegistrationDate(req.registrationDate());
        f.setPermitNo(blank(req.permitNo()));
        f.setContactPhone(blank(req.contactPhone()));
        f.setRemarks(blank(req.remarks()));
        Fleet saved = fleet.save(f);
        audit.record(id == null ? "FLEET_ADDED" : "FLEET_CHANGED", "Fleet", saved.getId(), saved.getCode());
        return toDto(saved, kinds());
    }

    /** A new secret for the unit's tracker; shown once, stored only hashed. */
    @Transactional
    public TrackerToken issueToken(UUID id) {
        Fleet f = load(id);
        if (f.getTrackingId() == null) {
            throw new BusinessRuleException("NO_TRACKER", "Set the unit's tracking id first");
        }
        String raw = Hashing.randomToken(32);
        f.setDeviceTokenHash(Hashing.sha256(raw));
        audit.record("TRACKER_TOKEN_ISSUED", "Fleet", f.getId(), f.getTrackingId());
        return new TrackerToken(f.getId(), f.getTrackingId(), raw);
    }

    public Fleet load(UUID id) {
        return fleet.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Fleet unit", id));
    }

    public Map<String, ConfigItem> kinds() {
        return config.byCode(ConfigList.UNIT_KIND);
    }

    /** "FLT-MAIN-2026-000001 · MV Amsidel Star (Container ship)". */
    public static String label(Fleet f, Map<String, ConfigItem> kinds) {
        ConfigItem k = kinds.get(f.getUnitKind().toUpperCase(Locale.ROOT));
        String kind = k == null ? f.getUnitKind() : k.getName();
        String id = f.getRegistrationNo() != null ? f.getRegistrationNo() : f.getCode();
        return id + (f.getName() == null ? "" : " · " + f.getName()) + " (" + kind + ")";
    }

    private FleetDto toDto(Fleet f, Map<String, ConfigItem> kinds) {
        ConfigItem k = kinds.get(f.getUnitKind().toUpperCase(Locale.ROOT));
        return FleetDto.from(f, k == null ? null : k.getName(), props.tracking().staleMinutes());
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
