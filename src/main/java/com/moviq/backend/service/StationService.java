/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.Option;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.TransferDtos.StationDto;
import com.moviq.backend.dto.TransferDtos.StationRequest;
import com.moviq.backend.entity.Station;
import com.moviq.backend.entity.StationType;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.StationRepository;
import com.moviq.backend.security.BrandContext;
import com.moviq.backend.security.TenantContext;
import com.moviq.backend.util.Specs;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** A brand's station points with their map positions: sea ports, airports, train stations, bus stops, hubs, warehouses. */
@Service
@RequiredArgsConstructor
public class StationService {

    private final StationRepository stations;
    private final BrandAccess brands;
    private final AuditService audit;
    private final TransactionTemplate tx;

    @Transactional(readOnly = true)
    public PageResponse<StationDto> list(String q, StationType type, Boolean active, Pageable pageable) {
        return PageResponse.of(stations.findAll(Specs.<Station>textSearch(q, "code", "name", "city", "country")
                .and(Specs.eq("stationType", type)).and(Specs.eq("active", active)), pageable), StationDto::from);
    }

    @Transactional(readOnly = true)
    public List<Option> options() {
        return stations.findByActiveTrueOrderByNameAsc().stream()
                .map(s -> new Option(s.getId(), s.getCode(), s.getName() + (s.getCity() == null ? "" : ", " + s.getCity()) + " · " + label(s.getStationType())))
                .toList();
    }

    @Transactional(readOnly = true)
    public Station require(UUID id) {
        return stations.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Station", id));
    }

    @Transactional
    public StationDto save(UUID id, StationRequest req) {
        Station s = id == null ? new Station() : require(id);
        if (id == null) {
            s.setBrandId(brands.brandFor(req.brandId()));
        }
        String code = req.code().trim().toUpperCase(Locale.ROOT);
        if ((id == null || !code.equalsIgnoreCase(s.getCode())) && stations.existsByCodeIgnoreCaseAndBrandId(code, s.getBrandId())) {
            throw ApiException.conflict("Station " + code + " already exists in this brand");
        }
        if ((req.latitude() == null) != (req.longitude() == null)) {
            throw ApiException.badRequest("Give both latitude and longitude, or neither");
        }
        s.setCode(code);
        s.setName(req.name().trim());
        s.setStationType(req.stationType());
        s.setAddress(blank(req.address()));
        s.setCity(blank(req.city()));
        s.setCountry(blank(req.country()));
        s.setLatitude(req.latitude());
        s.setLongitude(req.longitude());
        s.setActive(req.active() == null || req.active());
        Station saved = stations.save(s);
        audit.record(id == null ? "STATION_ADDED" : "STATION_CHANGED", "Station", saved.getId(), saved.getCode());
        return StationDto.from(saved);
    }

    /** Common sea ports, airports, train stations, bus stops and hubs for a brand that has no stations yet. */
    public void seedDefaults(UUID companyId, UUID brandId) {
        TenantContext.runAs(companyId, () -> BrandContext.callAs(BrandContext.ALL, () -> tx.execute(status -> {
            if (stations.countByBrandId(brandId) > 0) {
                return null;
            }
            for (Object[] d : DEFAULTS) {
                Station s = new Station();
                s.setBrandId(brandId);
                s.setCode((String) d[0]);
                s.setName((String) d[1]);
                s.setStationType((StationType) d[2]);
                s.setCity((String) d[3]);
                s.setCountry((String) d[4]);
                s.setLatitude((Double) d[5]);
                s.setLongitude((Double) d[6]);
                stations.save(s);
            }
            return null;
        })));
    }

    private static String label(StationType t) {
        String s = t.name().replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** code, name, type, city, country, latitude, longitude. */
    private static final Object[][] DEFAULTS = {
        {"INNSA", "Nhava Sheva port (JNPT)", StationType.SEA_PORT, "Mumbai", "India", 18.9500, 72.9500},
        {"INMUN", "Mundra port", StationType.SEA_PORT, "Mundra", "India", 22.7400, 69.7000},
        {"INMAA", "Chennai port", StationType.SEA_PORT, "Chennai", "India", 13.1000, 80.3000},
        {"INCOK", "Kochi port (Vallarpadam)", StationType.SEA_PORT, "Kochi", "India", 9.9900, 76.2600},
        {"BOM", "Mumbai airport (BOM)", StationType.AIRPORT, "Mumbai", "India", 19.0896, 72.8656},
        {"DEL", "Delhi airport (DEL)", StationType.AIRPORT, "Delhi", "India", 28.5562, 77.1000},
        {"BLR", "Bengaluru airport (BLR)", StationType.AIRPORT, "Bengaluru", "India", 13.1986, 77.7066},
        {"MAA", "Chennai airport (MAA)", StationType.AIRPORT, "Chennai", "India", 12.9941, 80.1709},
        {"HYD", "Hyderabad airport (HYD)", StationType.AIRPORT, "Hyderabad", "India", 17.2403, 78.4294},
        {"CSMT", "Mumbai CSMT train station", StationType.TRAIN_STATION, "Mumbai", "India", 18.9398, 72.8355},
        {"NDLS", "New Delhi train station", StationType.TRAIN_STATION, "Delhi", "India", 28.6430, 77.2190},
        {"MAS", "Chennai Central train station", StationType.TRAIN_STATION, "Chennai", "India", 13.0827, 80.2750},
        {"ICD-TKD", "Tughlakabad inland container depot", StationType.TRAIN_STATION, "Delhi", "India", 28.5050, 77.2800},
        {"BUS-PNQ", "Pune Swargate bus stand", StationType.BUS_STOP, "Pune", "India", 18.5018, 73.8636},
        {"BUS-BLR", "Bengaluru Majestic bus stand", StationType.BUS_STOP, "Bengaluru", "India", 12.9767, 77.5713},
        {"HUB-PNQ", "Pune hub", StationType.HUB, "Pune", "India", 18.5204, 73.8567},
        {"HUB-AMD", "Ahmedabad hub", StationType.HUB, "Ahmedabad", "India", 23.0225, 72.5714},
        {"HUB-CCU", "Kolkata hub", StationType.HUB, "Kolkata", "India", 22.5726, 88.3639},
        {"HUB-HYD", "Hyderabad hub", StationType.HUB, "Hyderabad", "India", 17.3850, 78.4867},
        {"HUB-BLR", "Bengaluru hub", StationType.HUB, "Bengaluru", "India", 12.9716, 77.5946},
        {"HUB-COK", "Kochi hub", StationType.HUB, "Kochi", "India", 9.9312, 76.2673},
        {"AEJEA", "Jebel Ali port", StationType.SEA_PORT, "Dubai", "UAE", 25.0112, 55.0617},
        {"DXB", "Dubai airport (DXB)", StationType.AIRPORT, "Dubai", "UAE", 25.2532, 55.3657},
        {"SGSIN", "Singapore port", StationType.SEA_PORT, "Singapore", "Singapore", 1.2640, 103.8400},
    };
}
