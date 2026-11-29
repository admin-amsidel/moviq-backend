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
import java.time.LocalDate;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/** An invoice against a booking (INV-MAIN-2026-000001): its parties, charges, tax, discount and total, generated here or uploaded. */
@Getter
@Setter
@Entity
@Table(name = "invoice")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class Invoice extends BrandedEntity {

    @Column(name = "invoice_number", nullable = false, length = 40, updatable = false)
    private String invoiceNumber;

    @Column(name = "booking_id", nullable = false, updatable = false)
    private UUID bookingId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "customer_name", nullable = false, length = 150)
    private String customerName;

    @Column(name = "customer_address", length = 400)
    private String customerAddress;

    @Column(name = "customer_tax_id", length = 40)
    private String customerTaxId;

    @Column(name = "supplier_name", length = 150)
    private String supplierName;

    @Column(name = "supplier_address", length = 300)
    private String supplierAddress;

    @Column(name = "invoice_date", nullable = false)
    private LocalDate invoiceDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private InvoiceDocStatus status = InvoiceDocStatus.ISSUED;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "transport_charge", nullable = false)
    private BigDecimal transportCharge = BigDecimal.ZERO;

    @Column(name = "packing_charge", nullable = false)
    private BigDecimal packingCharge = BigDecimal.ZERO;

    @Column(name = "labour_charge", nullable = false)
    private BigDecimal labourCharge = BigDecimal.ZERO;

    @Column(name = "additional_charge", nullable = false)
    private BigDecimal additionalCharge = BigDecimal.ZERO;

    @Column(name = "additional_label", length = 150)
    private String additionalLabel;

    @Column(name = "discount", nullable = false)
    private BigDecimal discount = BigDecimal.ZERO;

    /** Charges less the discount, before tax. */
    @Column(name = "subtotal", nullable = false)
    private BigDecimal subtotal = BigDecimal.ZERO;

    /** Tax / VAT in percent. */
    @Column(name = "tax_rate", nullable = false)
    private BigDecimal taxRate = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "total", nullable = false)
    private BigDecimal total = BigDecimal.ZERO;

    /** Successful payments against it, less refunds. */
    @Column(name = "amount_paid", nullable = false)
    private BigDecimal amountPaid = BigDecimal.ZERO;

    @Column(name = "notes", length = 1000)
    private String notes;

    /** GENERATED here, or UPLOADED (made elsewhere). */
    @Column(name = "source", nullable = false, length = 10)
    private String source = "GENERATED";

    /** An uploaded invoice's own number. */
    @Column(name = "external_number", length = 60)
    private String externalNumber;

    @Column(name = "revision", nullable = false)
    private int revision = 1;

    @Column(name = "cancelled_reason", length = 500)
    private String cancelledReason;

    public static final String GENERATED = "GENERATED";
    public static final String UPLOADED = "UPLOADED";

    /** The part of the booking it covers: the booking's own charges (not the additional ones), before tax. */
    public BigDecimal covered() {
        return transportCharge.add(packingCharge).add(labourCharge);
    }

    public BigDecimal due() {
        return total.subtract(amountPaid).max(BigDecimal.ZERO);
    }
}
