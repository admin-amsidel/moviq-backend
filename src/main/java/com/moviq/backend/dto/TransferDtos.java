/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.entity.Crew;
import com.moviq.backend.entity.CrewRole;
import com.moviq.backend.entity.CrewStatus;
import com.moviq.backend.entity.Fleet;
import com.moviq.backend.entity.FleetStatus;
import com.moviq.backend.entity.HealthStatus;
import com.moviq.backend.entity.Station;
import com.moviq.backend.entity.StationType;
import com.moviq.backend.entity.TransportClass;
import com.moviq.backend.entity.WeightUnit;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Transfer: stations, the fleet (every kind of transport), crew and tracker positions. */
public final class TransferDtos {

    private TransferDtos() {
    }

    // ---- stations ----

    public record StationDto(UUID id, UUID brandId, String code, String name, StationType stationType, String address, String city,
            String country, Double latitude, Double longitude, boolean active) {

        public static StationDto from(Station s) {
            return new StationDto(s.getId(), s.getBrandId(), s.getCode(), s.getName(), s.getStationType(), s.getAddress(), s.getCity(),
                    s.getCountry(), s.getLatitude(), s.getLongitude(), s.isActive());
        }
    }

    public record StationRequest(
            @NotBlank @Size(max = 20) String code,
            @NotBlank @Size(max = 120) String name,
            @NotNull StationType stationType,
            @Size(max = 300) String address,
            @Size(max = 80) String city,
            @Size(max = 80) String country,
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude,
            Boolean active,
            UUID brandId) {
    }

    // ---- fleet ----

    public record FleetDto(UUID id, UUID brandId, String code, String unitKind, String unitKindName, TransportClass transportClass,
            String name, String registrationNo, String trackingId, boolean trackerTokenIssued, BigDecimal capacityWeight,
            WeightUnit weightUnit, BigDecimal capacityKg, BigDecimal capacityCbm, FleetStatus status, boolean active, String insuranceNo,
            LocalDate insuranceValidUntil, LocalDate registrationDate, String permitNo, String contactPhone, String remarks,
            Double lastLatitude, Double lastLongitude, Double lastSpeed, Instant lastSeenAt, boolean stale) {

        public static FleetDto from(Fleet f, String kindName, int staleMinutes) {
            boolean stale = f.getLastSeenAt() == null || f.getLastSeenAt().isBefore(Instant.now().minusSeconds(staleMinutes * 60L));
            return new FleetDto(f.getId(), f.getBrandId(), f.getCode(), f.getUnitKind(), kindName == null ? f.getUnitKind() : kindName,
                    f.getTransportClass(), f.getName(), f.getRegistrationNo(), f.getTrackingId(), f.getDeviceTokenHash() != null,
                    f.getCapacityWeight(), f.getWeightUnit(), f.getCapacityKg(), f.getCapacityCbm(), f.getStatus(), f.isActive(),
                    f.getInsuranceNo(), f.getInsuranceValidUntil(), f.getRegistrationDate(), f.getPermitNo(), f.getContactPhone(),
                    f.getRemarks(), f.getLastLatitude(), f.getLastLongitude(), f.getLastSpeed(), f.getLastSeenAt(), stale);
        }
    }

    public record FleetRequest(
            /** The unique identifier; empty = numbered automatically. */
            @Size(max = 30) String code,
            /** A UNIT_KIND code from the owner's list: truck, ship, aircraft, train, bike... */
            @NotBlank @Size(max = 30) String unitKind,
            @Size(max = 120) String name,
            @Size(max = 40) String registrationNo,
            /** GPS / AIS tracker id. */
            @Size(max = 60) String trackingId,
            @DecimalMin("0") BigDecimal capacityWeight,
            WeightUnit weightUnit,
            @DecimalMin("0") BigDecimal capacityCbm,
            FleetStatus status,
            Boolean active,
            @Size(max = 60) String insuranceNo,
            LocalDate insuranceValidUntil,
            LocalDate registrationDate,
            @Size(max = 60) String permitNo,
            @Size(max = 30) String contactPhone,
            @Size(max = 1000) String remarks,
            UUID brandId) {
    }

    // ---- crew ----

    public record CrewDto(UUID id, UUID brandId, String code, String fullName, String phone, String email, LocalDate dateOfBirth,
            CrewRole crewRole, String licenseNo, LocalDate licenseFrom, LocalDate licenseExpiry, HealthStatus healthStatus,
            LocalDate lastCheckupDate, String fleetKind, UUID fleetId, String fleetLabel, BigDecimal experienceYears, LocalDate joinedDate,
            CrewStatus status, boolean active, UUID userId, String remarks) {

        public static CrewDto from(Crew c, String fleetLabel) {
            return new CrewDto(c.getId(), c.getBrandId(), c.getCode(), c.getFullName(), c.getPhone(), c.getEmail(), c.getDateOfBirth(),
                    c.getCrewRole(), c.getLicenseNo(), c.getLicenseFrom(), c.getLicenseExpiry(), c.getHealthStatus(), c.getLastCheckupDate(),
                    c.getFleetKind(), c.getFleetId(), fleetLabel, c.getExperienceYears(), c.getJoinedDate(), c.getStatus(), c.isActive(),
                    c.getUserId(), c.getRemarks());
        }
    }

    public record CrewRequest(
            @Size(max = 30) String code,
            @NotBlank @Size(max = 120) String fullName,
            @Size(max = 30) String phone,
            @Size(max = 120) String email,
            LocalDate dateOfBirth,
            @NotNull CrewRole crewRole,
            @Size(max = 60) String licenseNo,
            LocalDate licenseFrom,
            LocalDate licenseExpiry,
            HealthStatus healthStatus,
            LocalDate lastCheckupDate,
            @Size(max = 30) String fleetKind,
            UUID fleetId,
            @DecimalMin("0") @DecimalMax("70") BigDecimal experienceYears,
            LocalDate joinedDate,
            CrewStatus status,
            Boolean active,
            UUID userId,
            @Size(max = 1000) String remarks,
            UUID brandId) {
    }

    // ---- tracker positions ----

    public record GpsPoint(@NotNull Double latitude, @NotNull Double longitude, Double speed, Double heading, Double accuracy,
            Double altitude, @NotNull Instant recordedAt) {
    }

    public record IngestRequest(@NotEmpty @Size(max = 500) @Valid List<GpsPoint> points) {
    }

    public record IngestResult(int accepted, int rejected) {
    }

    public record LocationDto(double latitude, double longitude, Double speed, Double heading, Instant recordedAt, String source) {
    }

    public record LivePosition(UUID fleetId, UUID brandId, String code, String label, TransportClass transportClass, String unitKind,
            FleetStatus status, Double latitude, Double longitude, Double speed, Double heading, Instant lastSeenAt, boolean stale) {
    }

    public record TrackerToken(UUID fleetId, String trackingId, String token) {
    }
}
