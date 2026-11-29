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
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/** A payment against a booking (and optionally one of its invoices), or a refund of one: never changed once it succeeded. */
@Getter
@Setter
@Entity
@Table(name = "payment")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class Payment extends BrandedEntity {

    @Column(name = "payment_number", nullable = false, length = 40, updatable = false)
    private String paymentNumber;

    /** PAYMENT or REFUND. */
    @Column(name = "kind", nullable = false, length = 10)
    private String kind = "PAYMENT";

    /** The payment a refund gives back. */
    @Column(name = "refund_of", updatable = false)
    private UUID refundOf;

    @Column(name = "booking_id", nullable = false, updatable = false)
    private UUID bookingId;

    @Column(name = "invoice_id")
    private UUID invoiceId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "amount", nullable = false)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 20)
    private PaymentMethod method;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PaymentRecordStatus status;

    /** Transaction / reference number (bank, UTR, cheque, Razorpay payment ID). */
    @Column(name = "reference", length = 100)
    private String reference;

    @Column(name = "paid_at")
    private Instant paidAt;

    /** Remarks. */
    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "received_by", length = 120)
    private String receivedBy;

    @Column(name = "failure", length = 500)
    private String failure;

    @Column(name = "razorpay_order_id", length = 60)
    private String razorpayOrderId;

    @Column(name = "razorpay_payment_id", length = 60)
    private String razorpayPaymentId;

    @Column(name = "gateway_method", length = 20)
    private String gatewayMethod;

    /** Card network and last 4 digits, or the UPI ID / bank. */
    @Column(name = "gateway_detail", length = 150)
    private String gatewayDetail;

    public static final String PAYMENT = "PAYMENT";
    public static final String REFUND = "REFUND";

    public boolean refund() {
        return REFUND.equals(kind);
    }
}
