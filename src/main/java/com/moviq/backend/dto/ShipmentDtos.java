/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.dto.PackagingDtos.StationRef;
import com.moviq.backend.entity.BookingStatus;
import com.moviq.backend.entity.ShipmentStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Shipment management: shipments of confirmed bookings and their station-by-station updates. */
public final class ShipmentDtos {

    private ShipmentDtos() {
    }

    public record ShipmentRow(UUID id, UUID brandId, String shipmentNumber, String trackId, UUID bookingId, String bookingNumber,
            String customerName, ShipmentStatus status, String currentStationCode, String fleetCode, String crewName, Instant startAt,
            Instant lastUpdateAt, Instant expectedDeliveryAt, Instant createdAt) {
    }

    public record Ref(UUID id, String code, String label) {
    }

    /** A station update, as entered. */
    public record Update(UUID id, ShipmentStatus status, StationRef station, Instant arrivalAt, Instant departureAt, Ref fleet, Ref crew,
            String remarks, String source, String scannedCode, Double latitude, Double longitude, Instant occurredAt, String updatedBy,
            Instant updatedAt, String receivedBy, List<Proof> proofs) {
    }

    /** A proof of delivery attached to an update (its content is downloaded on its own). */
    public record Proof(UUID id, String fileName, String contentType, int sizeBytes, Instant createdAt) {
    }

    public record ScannedItem(UUID id, String itemType, String itemCode, String description, String stationCode, Instant scannedAt,
            String scannedBy) {
    }

    /** What the shipment carries and where it goes (from its booking). */
    public record BookingSummary(UUID id, String bookingNumber, BookingStatus status, String customerName, String receiverName,
            String receiverPhone, String receiverAddress, StationRef fromStation, StationRef toStation, Instant expectedDeliveryAt,
            int packageCount, BigDecimal totalWeightKg, List<String> lineCodes) {
    }

    public record ShipmentDetail(UUID id, UUID brandId, String brandCode, String brandName, String shipmentNumber, String trackId,
            ShipmentStatus status, Ref fleet, Ref crew, Instant startAt, StationRef currentStation, Instant lastUpdateAt, Instant deliveredAt,
            String remarks, BookingSummary booking, List<Update> updates, List<ScannedItem> items, Instant createdAt, String createdBy,
            /** Station updates can still be added. */
            boolean open) {
    }

    /** The shipment of a confirmed booking that has none yet (bookings confirmed before shipments existed). */
    public record CreateShipment(@NotNull UUID bookingId, UUID fleetId, UUID crewId, Instant startAt, @Size(max = 1000) String remarks) {
    }

    /** The shipment's own details (not its status: that changes only through station updates). */
    public record ShipmentChange(UUID fleetId, UUID crewId, Instant startAt, @Size(max = 1000) String remarks) {
    }

    /** A station update, typed in or after scanning a code. */
    public record UpdateRequest(
            @NotNull ShipmentStatus status,
            UUID stationId,
            Instant arrivalAt,
            Instant departureAt,
            UUID fleetId,
            UUID crewId,
            @Size(max = 1000) String remarks,
            /** The code scanned for this update (tracking ID, package or bundle barcode...); empty = typed in. */
            @Size(max = 60) String scannedCode,
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude,
            /** Who took the shipment (a delivery). */
            @Size(max = 150) String receivedBy) {
    }

    /** One update at a station, for the station's own log. */
    public record StationActivity(UUID id, UUID shipmentId, String shipmentNumber, String trackId, ShipmentStatus status, Instant arrivalAt,
            Instant departureAt, String fleetCode, String crewName, String remarks, String source, String scannedCode, Instant occurredAt,
            String updatedBy) {
    }

    /** What a scanned code points at: the shipment, and the package or bundle when the code was one. */
    public record Resolved(ShipmentDetail shipment, String codeType, String itemCode) {
    }
}
