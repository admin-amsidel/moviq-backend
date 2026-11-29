/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/**
 * A transportation booking of packages and bundles for one customer (BKG-MAIN-2026-000001), with its own tracking ID
 * (TRK...), parties, stations, schedule, cost from the packages' charges, and its invoice and payment summary.
 */
@Getter
@Setter
@Entity
@Table(name = "booking")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class Booking extends BrandedEntity {

    @Column(name = "booking_number", nullable = false, length = 40, updatable = false)
    private String bookingNumber;

    @Column(name = "track_id", nullable = false, length = 20, updatable = false)
    private String trackId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "customer_name", nullable = false, length = 150)
    private String customerName;

    @Column(name = "supplier_id")
    private UUID supplierId;

    @Column(name = "supplier_name", length = 150)
    private String supplierName;

    @Column(name = "supplier_phone", length = 30)
    private String supplierPhone;

    @Column(name = "supplier_address", length = 300)
    private String supplierAddress;

    @Column(name = "receiver_name", length = 150)
    private String receiverName;

    @Column(name = "receiver_phone", length = 30)
    private String receiverPhone;

    @Column(name = "receiver_address", length = 300)
    private String receiverAddress;

    @Column(name = "from_station_id")
    private UUID fromStationId;

    @Column(name = "to_station_id")
    private UUID toStationId;

    @Column(name = "booking_date", nullable = false)
    private LocalDate bookingDate;

    @Column(name = "start_at")
    private Instant startAt;

    @Column(name = "expected_delivery_at")
    private Instant expectedDeliveryAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "package_count", nullable = false)
    private int packageCount;

    @Column(name = "total_weight_kg", nullable = false)
    private BigDecimal totalWeightKg = BigDecimal.ZERO;

    @Column(name = "total_volume_cbm", nullable = false)
    private BigDecimal totalVolumeCbm = BigDecimal.ZERO;

    /** Total transportation cost: the sum of the packages' charges. */
    @Column(name = "total_cost", nullable = false)
    private BigDecimal totalCost = BigDecimal.ZERO;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status = BookingStatus.BOOKED;

    @Enumerated(EnumType.STRING)
    @Column(name = "invoice_status", nullable = false, length = 20)
    private InvoiceStatus invoiceStatus = InvoiceStatus.NOT_INVOICED;

    /** The booking's invoice numbers, comma separated (kept up to date from its invoices). */
    @Column(name = "invoice_ids", length = 1000)
    private String invoiceIds;

    /** Total of the booking's active invoices. */
    @Column(name = "invoiced_amount", nullable = false)
    private BigDecimal invoicedAmount = BigDecimal.ZERO;

    @Column(name = "invoice_count", nullable = false)
    private int invoiceCount;

    @Column(name = "payment_count", nullable = false)
    private int paymentCount;

    /** Successful payments less refunds. */
    @Column(name = "paid_amount", nullable = false)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    /** How the customer pays: cash, bank transfer, card, UPI, online... */
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_type", length = 20)
    private PaymentMethod paymentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 20)
    private PaymentStatus paymentStatus = PaymentStatus.UNPAID;

    @Column(name = "current_fleet_id")
    private UUID currentFleetId;

    @Column(name = "current_crew_id")
    private UUID currentCrewId;

    @Column(name = "current_station_id")
    private UUID currentStationId;

    @Column(length = 1000)
    private String remarks;
}
