/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.config.AppProperties;
import com.moviq.backend.dto.TransferDtos.GpsPoint;
import com.moviq.backend.dto.TransferDtos.IngestResult;
import com.moviq.backend.dto.TransferDtos.LivePosition;
import com.moviq.backend.dto.TransferDtos.LocationDto;
import com.moviq.backend.entity.ConfigItem;
import com.moviq.backend.entity.Fleet;
import com.moviq.backend.entity.GpsLocation;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.BusinessRuleException;
import com.moviq.backend.repository.FleetRepository;
import com.moviq.backend.repository.GpsLocationRepository;
import com.moviq.backend.security.TenantContext;
import com.moviq.backend.util.Hashing;
import jakarta.persistence.EntityManager;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Where the fleet is: trackers (GPS on trucks, AIS on ships, ADS-B on aircraft, apps on phones) send positions with
 * their tracking id and token; the live map shows each unit's last position, grey when it has gone quiet.
 */
@Service
@RequiredArgsConstructor
public class TrackingService {

    private final FleetRepository fleet;
    private final GpsLocationRepository locations;
    private final FleetService fleetService;
    private final EntityManager entityManager;
    private final TransactionTemplate tx;
    private final AppProperties props;

    @Transactional(readOnly = true)
    public List<LivePosition> live() {
        Map<String, ConfigItem> kinds = fleetService.kinds();
        Instant staleBefore = Instant.now().minus(Duration.ofMinutes(props.tracking().staleMinutes()));
        return fleet.findByActiveTrueOrderByCodeAsc().stream()
                .map(f -> new LivePosition(f.getId(), f.getBrandId(), f.getCode(), FleetService.label(f, kinds), f.getTransportClass(),
                        f.getUnitKind(), f.getStatus(), f.getLastLatitude(), f.getLastLongitude(), f.getLastSpeed(), f.getLastHeading(),
                        f.getLastSeenAt(), f.getLastSeenAt() == null || f.getLastSeenAt().isBefore(staleBefore)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LocationDto> history(UUID fleetId, Instant from, Instant to) {
        fleetService.load(fleetId);
        Instant end = to == null ? Instant.now() : to;
        Instant start = from == null ? end.minus(Duration.ofHours(24)) : from;
        return locations.findByFleetIdAndRecordedAtBetweenOrderByRecordedAtAsc(fleetId, start, end).stream()
                .map(l -> new LocationDto(l.getLatitude(), l.getLongitude(), l.getSpeed(), l.getHeading(), l.getRecordedAt(), l.getSource()))
                .toList();
    }

    /** Positions from a tracker, found by its tracking id and checked against its token (no sign-in). */
    public IngestResult ingest(String trackingId, String token, List<GpsPoint> points) {
        Object[] row = TenantContext.callAs(TenantContext.NONE, () -> tx.execute(s -> {
            @SuppressWarnings("unchecked")
            List<Object[]> rows = entityManager.createNativeQuery(
                    "select id, company_id, device_token_hash from {h-schema}fleet where tracking_id = :t").setParameter("t", trackingId).getResultList();
            return rows.isEmpty() ? null : rows.getFirst();
        }));
        if (row == null || row[2] == null || token == null
                || !MessageDigest.isEqual(((String) row[2]).getBytes(StandardCharsets.UTF_8), Hashing.sha256(token).getBytes(StandardCharsets.UTF_8))) {
            throw ApiException.unauthorized("Unknown tracker or wrong token");
        }
        UUID fleetId = (UUID) row[0];
        return TenantContext.callAs((UUID) row[1], () -> tx.execute(s -> store(fleetId, trackingId, points, "TRACKER")));
    }

    /** Development aid: a position near the last one (only when tracking.simulator-enabled). */
    @Transactional
    public LocationDto simulate(UUID fleetId) {
        if (!props.tracking().simulatorEnabled()) {
            throw new BusinessRuleException("SIMULATOR_OFF", "The tracker simulator is switched off");
        }
        Fleet f = fleetService.load(fleetId);
        double lat = (f.getLastLatitude() == null ? 19.07 : f.getLastLatitude()) + ThreadLocalRandom.current().nextDouble(-0.05, 0.05);
        double lng = (f.getLastLongitude() == null ? 72.87 : f.getLastLongitude()) + ThreadLocalRandom.current().nextDouble(-0.05, 0.05);
        store(fleetId, "SIMULATOR", List.of(new GpsPoint(lat, lng, 40.0, 90.0, null, null, Instant.now())), "SIMULATOR");
        return new LocationDto(lat, lng, 40.0, 90.0, Instant.now(), "SIMULATOR");
    }

    private IngestResult store(UUID fleetId, String deviceId, List<GpsPoint> points, String source) {
        Fleet f = fleet.findById(fleetId).orElseThrow();
        Instant latest = f.getLastSeenAt();
        Instant tooNew = Instant.now().plus(Duration.ofMinutes(props.tracking().maxFutureSkewMinutes()));
        int ok = 0;
        int bad = 0;
        for (GpsPoint p : points) {
            if (Math.abs(p.latitude()) > 90 || Math.abs(p.longitude()) > 180 || p.recordedAt().isAfter(tooNew)
                    || locations.existsByFleetIdAndRecordedAt(fleetId, p.recordedAt())) {
                bad++;
                continue;
            }
            GpsLocation l = new GpsLocation();
            l.setFleetId(fleetId);
            l.setDeviceId(deviceId);
            l.setLatitude(p.latitude());
            l.setLongitude(p.longitude());
            l.setSpeed(p.speed());
            l.setHeading(p.heading());
            l.setAccuracy(p.accuracy());
            l.setAltitude(p.altitude());
            l.setRecordedAt(p.recordedAt());
            l.setReceivedAt(Instant.now());
            l.setSource(source);
            locations.save(l);
            ok++;
            if (latest == null || p.recordedAt().isAfter(latest)) {
                latest = p.recordedAt();
                f.setLastLatitude(p.latitude());
                f.setLastLongitude(p.longitude());
                f.setLastSpeed(p.speed());
                f.setLastHeading(p.heading());
                f.setLastSeenAt(p.recordedAt());
            }
        }
        return new IngestResult(ok, bad);
    }
}
