/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.Option;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.TransferDtos.CrewDto;
import com.moviq.backend.dto.TransferDtos.CrewRequest;
import com.moviq.backend.entity.ConfigItem;
import com.moviq.backend.entity.ConfigList;
import com.moviq.backend.entity.Crew;
import com.moviq.backend.entity.CrewRole;
import com.moviq.backend.entity.CrewStatus;
import com.moviq.backend.entity.Fleet;
import com.moviq.backend.entity.HealthStatus;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.CrewRepository;
import com.moviq.backend.repository.FleetRepository;
import com.moviq.backend.util.Specs;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Crew: drivers, captains, pilots, loco pilots... with licences, health check-ups and the fleet unit they work on. */
@Service
@RequiredArgsConstructor
public class CrewService {

    private final CrewRepository crew;
    private final FleetRepository fleet;
    private final ConfigService config;
    private final NumberSequenceService sequences;
    private final BrandAccess brands;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<CrewDto> list(String q, CrewRole role, HealthStatus health, CrewStatus status, Boolean active, Pageable pageable) {
        Specification<Crew> spec = Specs.<Crew>textSearch(q, "code", "fullName", "phone", "licenseNo")
                .and(Specs.eq("crewRole", role)).and(Specs.eq("healthStatus", health)).and(Specs.eq("status", status)).and(Specs.eq("active", active));
        Page<Crew> page = crew.findAll(spec, pageable);
        Map<UUID, String> units = units(page.getContent().stream().map(Crew::getFleetId).toList());
        return PageResponse.of(page, c -> CrewDto.from(c, units.get(c.getFleetId())));
    }

    @Transactional(readOnly = true)
    public List<Option> options() {
        return crew.findByActiveTrueOrderByFullNameAsc().stream()
                .map(c -> new Option(c.getId(), c.getCode(), c.getFullName() + " · " + label(c.getCrewRole().name()))).toList();
    }

    @Transactional(readOnly = true)
    public CrewDto get(UUID id) {
        Crew c = load(id);
        return CrewDto.from(c, units(java.util.Collections.singletonList(c.getFleetId())).get(c.getFleetId()));
    }

    @Transactional
    public CrewDto save(UUID id, CrewRequest req) {
        Crew c = id == null ? new Crew() : load(id);
        if (id == null) {
            c.setBrandId(brands.brandFor(req.brandId()));
            c.setCode(req.code() == null || req.code().isBlank() ? sequences.next("CRW", brands.code(c.getBrandId()))
                    : req.code().trim().toUpperCase(Locale.ROOT));
        }
        if (req.fleetKind() != null && !req.fleetKind().isBlank()) {
            c.setFleetKind(config.require(ConfigList.UNIT_KIND, req.fleetKind(), c.getBrandId()).getCode());
        } else {
            c.setFleetKind(null);
        }
        if (req.fleetId() != null) {
            Fleet f = fleet.findById(req.fleetId()).orElseThrow(() -> ApiException.badRequest("Fleet unit not found"));
            brands.same(c.getBrandId(), f.getBrandId(), "The fleet unit");
            if (c.getFleetKind() == null) {
                c.setFleetKind(f.getUnitKind());
            }
        }
        if (req.licenseFrom() != null && req.licenseExpiry() != null && req.licenseExpiry().isBefore(req.licenseFrom())) {
            throw ApiException.badRequest("The licence cannot expire before it starts");
        }
        if (req.dateOfBirth() != null && req.dateOfBirth().isAfter(LocalDate.now().minusYears(16))) {
            throw ApiException.badRequest("Crew must be at least 16 years old");
        }
        c.setFullName(req.fullName().trim());
        c.setPhone(blank(req.phone()));
        c.setEmail(blank(req.email()));
        c.setDateOfBirth(req.dateOfBirth());
        c.setCrewRole(req.crewRole());
        c.setLicenseNo(blank(req.licenseNo()));
        c.setLicenseFrom(req.licenseFrom());
        c.setLicenseExpiry(req.licenseExpiry());
        c.setHealthStatus(req.healthStatus() == null ? HealthStatus.FIT : req.healthStatus());
        c.setLastCheckupDate(req.lastCheckupDate());
        c.setFleetId(req.fleetId());
        c.setExperienceYears(req.experienceYears());
        c.setJoinedDate(req.joinedDate());
        if (req.status() != null) {
            c.setStatus(req.status());
        }
        c.setActive(req.active() == null || req.active());
        c.setUserId(req.userId());
        c.setRemarks(blank(req.remarks()));
        Crew saved = crew.save(c);
        audit.record(id == null ? "CREW_ADDED" : "CREW_CHANGED", "Crew", saved.getId(), saved.getCode() + " " + saved.getFullName());
        return CrewDto.from(saved, units(java.util.Collections.singletonList(saved.getFleetId())).get(saved.getFleetId()));
    }

    public Crew load(UUID id) {
        return crew.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Crew member", id));
    }

    private Map<UUID, String> units(List<UUID> ids) {
        Map<String, ConfigItem> kinds = config.byCode(ConfigList.UNIT_KIND);
        return fleet.findAllById(ids.stream().filter(java.util.Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(Fleet::getId, f -> FleetService.label(f, kinds), (a, b) -> a));
    }

    private static String label(String code) {
        String s = code.replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

}
