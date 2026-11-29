/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.dto.PackagingDtos.StationRef;
import com.moviq.backend.entity.BookingStatus;
import com.moviq.backend.entity.InvoiceStatus;
import com.moviq.backend.entity.PaymentMethod;
import com.moviq.backend.entity.PaymentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Booking management: bookings of packages and bundles with a tracking ID, cost, invoices and payments. */
public final class BookingDtos {

    private BookingDtos() {
    }

    public record BookingRow(UUID id, UUID brandId, String bookingNumber, String trackId, BookingStatus status, String customerName,
            String receiverName, String fromStationCode, String toStationCode, int packageCount, BigDecimal totalWeightKg, BigDecimal totalCost,
            String currency, InvoiceStatus invoiceStatus, PaymentStatus paymentStatus, LocalDate bookingDate, Instant startAt,
            Instant expectedDeliveryAt, Instant createdAt) {
    }

    /** A package or a whole bundle on a booking (or that could be put on one). */
    public record Line(UUID id, int lineNo, String lineType, UUID packageId, UUID bundleId, String code, String description, int packageCount,
            BigDecimal weightKg, BigDecimal volumeCbm, BigDecimal charge, String currency, String status, List<String> packageCodes,
            String consigneeName, String destination) {
    }


    public record HistoryDto(UUID id, String action, String summary, BookingStatus status, BigDecimal totalCost, String username,
            Instant occurredAt) {
    }

    public record BookingDetail(UUID id, UUID brandId, String brandCode, String brandName, String bookingNumber, String trackId,
            BookingStatus status, UUID customerId, String customerName, UUID supplierId, String supplierName, String supplierPhone,
            String supplierAddress, String receiverName, String receiverPhone, String receiverAddress, StationRef fromStation,
            StationRef toStation, LocalDate bookingDate, Instant startAt, Instant expectedDeliveryAt, Instant confirmedAt, Instant deliveredAt,
            int packageCount, BigDecimal totalWeightKg, BigDecimal totalVolumeCbm, String remarks, List<Line> lines, com.moviq.backend.dto.FinanceDtos.BookingMoney money,
            List<HistoryDto> history, Instant createdAt, String createdBy, Instant updatedAt, String updatedBy,
            /** Its shipment (from the confirmation on). */
            UUID shipmentId, String shipmentNumber, String shipmentStatus,
            /** Still before shipment confirmation: may be changed. */
            boolean editable, boolean confirmable, boolean cancellable) {
    }

    /** What a selection of packages and bundles would make: its lines, totals, cost and the details taken from the records. */
    public record Preview(List<Line> lines, int packageCount, BigDecimal totalWeightKg, BigDecimal totalVolumeCbm, BigDecimal totalCost,
            String currency, UUID supplierId, String supplierName, String supplierPhone, String supplierAddress, String receiverName,
            String receiverPhone, String receiverAddress, UUID fromStationId, UUID toStationId, Instant startAt, Instant expectedDeliveryAt,
            List<String> notes) {
    }

    public record PreviewRequest(UUID brandId, UUID bookingId, @NotNull UUID customerId, @Size(max = 300) List<UUID> packageIds,
            @Size(max = 100) List<UUID> bundleIds) {
    }

    public record BookingRequest(
            UUID brandId,
            @NotNull UUID customerId,
            @Size(max = 300) List<UUID> packageIds,
            @Size(max = 100) List<UUID> bundleIds,
            UUID supplierId,
            @Size(max = 150) String supplierName,
            @Size(max = 30) String supplierPhone,
            @Size(max = 300) String supplierAddress,
            @Size(max = 150) String receiverName,
            @Size(max = 30) String receiverPhone,
            @Size(max = 300) String receiverAddress,
            UUID fromStationId,
            UUID toStationId,
            LocalDate bookingDate,
            Instant startAt,
            Instant expectedDeliveryAt,
            PaymentMethod paymentType,
            @Size(max = 1000) String remarks) {
    }
}
