/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.dto.ShipmentDtos.Proof;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Shipment tracking: a booking's journey as a timeline, from booking to delivery. The server decides what each viewer
 * sees: staff the whole picture (with money when they may see finance), customers their own bookings without internal
 * money, supplier or staff details, and the public page (tracking ID only) the journey with names masked.
 */
public final class TrackDtos {

    private TrackDtos() {
    }

    /** INTERNAL (staff), CUSTOMER (signed-in customer, own bookings), PUBLIC (no sign-in, tracking ID only). */
    public enum Level { INTERNAL, CUSTOMER, PUBLIC }

    /** Completed, in progress (the current stage), pending (still to come), delayed (behind schedule), exception (failed, held, returned...). */
    public enum StepState { COMPLETED, IN_PROGRESS, PENDING, DELAYED, EXCEPTION }

    /** A label and its value (or a time, shown in the viewer's own time zone), shown when a step is opened. */
    public record Fact(String label, String value, Instant at) {
    }

    /** A package or bundle barcode scanned with a station update. */
    public record Scan(String itemType, String itemCode, String description, Instant scannedAt, String scannedBy) {
    }

    /**
     * One step of the journey. Done steps have {@code at} (when it happened); pending ones may have {@code plannedAt}.
     * {@code status} is the shipment status the update set (empty for booking steps and steps still to come).
     */
    public record Step(String key, String title, StepState state, Instant at, Instant plannedAt, String station, String stationCode,
            String status, String note, String remarks, List<Fact> facts, List<Scan> scans, List<Proof> proofs, String source,
            String updatedBy) {
    }

    /** A station on the route: where it started, passed through, is now, and is still to go. */
    public record RouteStop(String code, String name, String city, Double latitude, Double longitude, String role, String state,
            Instant plannedArrival, Instant arrivedAt, Instant departedAt) {
    }

    /** A package or bundle carried. */
    public record Item(String type, String code, String description, int packageCount, BigDecimal weightKg, BigDecimal volumeCbm,
            String status) {
    }

    public record Party(String role, String name, String phone, String address) {
    }

    /** The booking's money (staff who may see finance only). */
    public record Money(String currency, BigDecimal totalCost, BigDecimal invoiced, BigDecimal paid, BigDecimal outstanding,
            String invoiceStatus, String paymentStatus, String invoiceIds) {
    }

    public record Ref(String code, String label) {
    }

    public record TrackView(
            Level level,
            /** What the search matched: TRACKING_ID, BOOKING, SHIPMENT, PACKAGE or BUNDLE, and the code itself. */
            String matchedType,
            String matchedCode,
            String brandName,
            String brandCode,
            String trackId,
            UUID bookingId,
            String bookingNumber,
            UUID shipmentId,
            String shipmentNumber,
            /** The shipment's status, or the booking's while it has no shipment. */
            String status,
            /** The journey at a glance: in progress, delayed, exception, completed (delivered) or pending (not started). */
            StepState indicator,
            String indicatorNote,
            String origin,
            String destination,
            String mode,
            Instant bookedAt,
            Instant expectedDeliveryAt,
            Instant deliveredAt,
            Instant lastUpdateAt,
            String currentStation,
            Ref fleet,
            Ref crew,
            int packageCount,
            BigDecimal totalWeightKg,
            BigDecimal totalVolumeCbm,
            List<RouteStop> route,
            List<Step> steps,
            List<Item> items,
            List<Party> parties,
            Money money,
            /** Delivered, returned or cancelled: nothing more will happen. */
            boolean finished,
            Instant generatedAt) {
    }
}
