/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.Option;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.TransferDtos.CrewDto;
import com.moviq.backend.dto.TransferDtos.CrewRequest;
import com.moviq.backend.dto.TransferDtos.FleetDto;
import com.moviq.backend.dto.TransferDtos.FleetRequest;
import com.moviq.backend.dto.TransferDtos.IngestRequest;
import com.moviq.backend.dto.TransferDtos.IngestResult;
import com.moviq.backend.dto.TransferDtos.LivePosition;
import com.moviq.backend.dto.TransferDtos.LocationDto;
import com.moviq.backend.dto.TransferDtos.StationDto;
import com.moviq.backend.dto.TransferDtos.StationRequest;
import com.moviq.backend.dto.TransferDtos.TrackerToken;
import com.moviq.backend.entity.CrewRole;
import com.moviq.backend.entity.CrewStatus;
import com.moviq.backend.entity.FleetStatus;
import com.moviq.backend.entity.HealthStatus;
import com.moviq.backend.entity.StationType;
import com.moviq.backend.entity.TransportClass;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.CrewService;
import com.moviq.backend.service.FleetService;
import com.moviq.backend.service.StationService;
import com.moviq.backend.service.TrackingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Transfer: fleet, crew, stations and tracker positions. */
@Tag(name = "Transfer")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class TransferController {

    private final FleetService fleet;
    private final CrewService crew;
    private final StationService stations;
    private final TrackingService tracking;

    // ---- fleet ----

    @GetMapping("/fleet")
    @Checkpoint({Menus.FLEET})
    public PageResponse<FleetDto> fleet(@RequestParam(required = false) String q, @RequestParam(required = false) TransportClass transportClass,
            @RequestParam(required = false) String unitKind, @RequestParam(required = false) FleetStatus status,
            @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String sort) {
        return fleet.list(q, transportClass, unitKind, status, active, PageRequests.of(page, size, sort, "+code"));
    }

    @GetMapping("/fleet/options")
    // also for shipments: station updates and assigning fleet and crew
    @Checkpoint({Menus.FLEET, Menus.CREW, Menus.LIVE_MAP, Menus.SHIPMENT_UPDATE, Menus.SHIPMENT_EDIT})
    public List<Option> fleetOptions(@RequestParam(required = false) TransportClass transportClass) {
        return fleet.options(transportClass);
    }

    @GetMapping("/fleet/{id}")
    @Checkpoint({Menus.FLEET})
    public FleetDto fleetUnit(@PathVariable UUID id) {
        return fleet.get(id);
    }

    @PostMapping("/fleet")
    @Checkpoint({Menus.TRANSFER_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public FleetDto addFleet(@Valid @RequestBody FleetRequest body) {
        return fleet.save(null, body);
    }

    @PutMapping("/fleet/{id}")
    @Checkpoint({Menus.TRANSFER_EDIT})
    public FleetDto changeFleet(@PathVariable UUID id, @Valid @RequestBody FleetRequest body) {
        return fleet.save(id, body);
    }

    @PostMapping("/fleet/{id}/tracker-token")
    @Checkpoint({Menus.TRACKER})
    public TrackerToken trackerToken(@PathVariable UUID id) {
        return fleet.issueToken(id);
    }

    // ---- crew ----

    @GetMapping("/crew")
    @Checkpoint({Menus.CREW})
    public PageResponse<CrewDto> crew(@RequestParam(required = false) String q, @RequestParam(required = false) CrewRole role,
            @RequestParam(required = false) HealthStatus health, @RequestParam(required = false) CrewStatus status,
            @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String sort) {
        return crew.list(q, role, health, status, active, PageRequests.of(page, size, sort, "+fullName"));
    }

    @GetMapping("/crew/options")
    @Checkpoint({Menus.CREW, Menus.FLEET, Menus.USERS, Menus.SHIPMENT_UPDATE, Menus.SHIPMENT_EDIT})
    public List<Option> crewOptions() {
        return crew.options();
    }

    @GetMapping("/crew/{id}")
    @Checkpoint({Menus.CREW})
    public CrewDto crewMember(@PathVariable UUID id) {
        return crew.get(id);
    }

    @PostMapping("/crew")
    @Checkpoint({Menus.TRANSFER_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public CrewDto addCrew(@Valid @RequestBody CrewRequest body) {
        return crew.save(null, body);
    }

    @PutMapping("/crew/{id}")
    @Checkpoint({Menus.TRANSFER_EDIT})
    public CrewDto changeCrew(@PathVariable UUID id, @Valid @RequestBody CrewRequest body) {
        return crew.save(id, body);
    }

    // ---- stations ----

    @GetMapping("/stations")
    @Checkpoint({Menus.STATIONS})
    public PageResponse<StationDto> stations(@RequestParam(required = false) String q, @RequestParam(required = false) StationType type,
            @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String sort) {
        return stations.list(q, type, active, PageRequests.of(page, size, sort, "+name"));
    }

    /** Pick lists (warehouses, packages, bookings, scanning). */
    @GetMapping("/stations/options")
    public List<Option> stationOptions() {
        return stations.options();
    }

    @PostMapping("/stations")
    @Checkpoint({Menus.TRANSFER_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public StationDto addStation(@Valid @RequestBody StationRequest body) {
        return stations.save(null, body);
    }

    @PutMapping("/stations/{id}")
    @Checkpoint({Menus.TRANSFER_EDIT})
    public StationDto changeStation(@PathVariable UUID id, @Valid @RequestBody StationRequest body) {
        return stations.save(id, body);
    }

    // ---- positions ----

    @GetMapping("/tracking/live")
    @Checkpoint({Menus.LIVE_MAP})
    public List<LivePosition> live() {
        return tracking.live();
    }

    @GetMapping("/tracking/fleet/{id}/history")
    @Checkpoint({Menus.TRACKER})
    public List<LocationDto> history(@PathVariable UUID id, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        return tracking.history(id, from, to);
    }

    @PostMapping("/tracking/fleet/{id}/simulate")
    @Checkpoint({Menus.TRACKER, Menus.LIVE_MAP})
    public LocationDto simulate(@PathVariable UUID id) {
        return tracking.simulate(id);
    }

    /** Trackers post positions here with their tracking id and token (no sign-in). */
    @PostMapping("/tracking/ingest")
    public IngestResult ingest(@RequestHeader("X-Tracking-Id") String trackingId, @RequestHeader("X-Tracker-Token") String token,
            @Valid @RequestBody IngestRequest body) {
        return tracking.ingest(trackingId, token, body.points());
    }
}
