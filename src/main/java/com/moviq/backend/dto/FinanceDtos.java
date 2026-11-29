/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.entity.BookingStatus;
import com.moviq.backend.entity.InvoiceDocStatus;
import com.moviq.backend.entity.InvoiceStatus;
import com.moviq.backend.entity.PaymentMethod;
import com.moviq.backend.entity.PaymentRecordStatus;
import com.moviq.backend.entity.PaymentStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Finance: invoices against bookings, payments and refunds, online payment through Razorpay. */
public final class FinanceDtos {

    private FinanceDtos() {
    }

    // ---------------------------------------------------------------- invoices

    public record InvoiceRow(UUID id, UUID brandId, String invoiceNumber, String externalNumber, String source, UUID bookingId,
            String bookingNumber, UUID customerId, String customerName, LocalDate invoiceDate, LocalDate dueDate, InvoiceDocStatus status,
            boolean overdue, BigDecimal total, BigDecimal amountPaid, BigDecimal due, String currency, int revision, Instant createdAt) {
    }

    public record InvoiceLine(int lineNo, String chargeCode, String description, BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount) {
    }

    /** A package or bundle of the booking, shown on the invoice. */
    public record Carried(String type, String code, String description, int packageCount, BigDecimal weightKg, BigDecimal volumeCbm) {
    }

    public record FileDto(UUID id, String kind, Integer revision, String fileName, String contentType, int sizeBytes, Instant createdAt,
            String createdBy) {
    }

    public record HistoryDto(UUID id, String action, String summary, BigDecimal total, String status, String username, Instant occurredAt) {
    }

    public record InvoiceDetail(UUID id, UUID brandId, String brandCode, String brandName, String invoiceNumber, String externalNumber,
            String source, int revision, UUID bookingId, String bookingNumber, String trackId, BookingStatus bookingStatus, UUID customerId,
            String customerName, String customerAddress, String customerTaxId, String supplierName, String supplierAddress, LocalDate invoiceDate,
            LocalDate dueDate, InvoiceDocStatus status, boolean overdue, String currency, BigDecimal transportCharge, BigDecimal packingCharge,
            BigDecimal labourCharge, BigDecimal additionalCharge, String additionalLabel, BigDecimal discount, BigDecimal subtotal,
            BigDecimal taxRate, BigDecimal taxAmount, BigDecimal total, BigDecimal amountPaid, BigDecimal due, String notes,
            String cancelledReason, List<InvoiceLine> lines, List<Carried> carried, List<FileDto> files, List<HistoryDto> history,
            List<PaymentDto> payments, Instant createdAt, String createdBy, boolean editable, boolean payableOnline) {
    }

    /** What a new invoice for the booking starts with: the part of the booking not invoiced yet, its parties, tax and terms. */
    public record InvoiceDraft(UUID bookingId, String bookingNumber, String customerName, String customerAddress, String customerTaxId,
            String supplierName, String supplierAddress, String currency, BigDecimal bookingAmount, BigDecimal alreadyInvoiced,
            BigDecimal remaining, BigDecimal transportCharge, BigDecimal packingCharge, BigDecimal labourCharge, BigDecimal taxRate,
            LocalDate invoiceDate, LocalDate dueDate, List<Carried> carried, List<String> notes) {
    }

    public record InvoiceRequest(
            @NotNull UUID bookingId,
            LocalDate invoiceDate,
            LocalDate dueDate,
            @DecimalMin("0") BigDecimal transportCharge,
            @DecimalMin("0") BigDecimal packingCharge,
            @DecimalMin("0") BigDecimal labourCharge,
            @DecimalMin("0") BigDecimal additionalCharge,
            @Size(max = 150) String additionalLabel,
            @DecimalMin("0") BigDecimal discount,
            @DecimalMin("0") @DecimalMax("100") BigDecimal taxRate,
            @Size(max = 150) String supplierName,
            @Size(max = 300) String supplierAddress,
            /** An uploaded invoice's own number. */
            @Size(max = 60) String externalNumber,
            @Size(max = 1000) String notes) {
    }

    public record CancelRequest(@Size(max = 500) String reason) {
    }

    // ---------------------------------------------------------------- payments

    public record ReceiptDto(UUID id, String fileName, String contentType, int sizeBytes, Instant createdAt, String createdBy) {
    }

    public record PaymentDto(UUID id, UUID brandId, String paymentNumber, String kind, UUID refundOf, String refundOfNumber, UUID bookingId,
            String bookingNumber, UUID invoiceId, String invoiceNumber, UUID customerId, String customerName, BigDecimal amount, String currency,
            PaymentMethod method, PaymentRecordStatus status, String reference, Instant paidAt, String remarks, String receivedBy, String failure,
            String razorpayOrderId, String razorpayPaymentId, String gatewayDetail, BigDecimal refunded, List<ReceiptDto> receipts,
            Instant createdAt) {
    }

    public record PaymentRequest(
            @NotNull UUID bookingId,
            UUID invoiceId,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotNull PaymentMethod method,
            @Size(max = 100) String reference,
            Instant paidAt,
            @Size(max = 500) String remarks) {
    }

    public record RefundRequest(
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            /** Through Razorpay (to the card or UPI ID) for an online payment; otherwise recorded as paid back by hand. */
            Boolean viaGateway,
            PaymentMethod method,
            @Size(max = 100) String reference,
            @Size(max = 500) String remarks) {

        public boolean gateway() {
            return Boolean.TRUE.equals(viaGateway);
        }
    }

    /** The booking's money: what it costs, what was invoiced and paid, what is still owed. */
    public record BookingMoney(BigDecimal bookingAmount, String currency, BigDecimal totalInvoiced, BigDecimal totalPaid, BigDecimal refunded,
            BigDecimal outstanding, BigDecimal overpaid, int invoiceCount, int paymentCount, InvoiceStatus invoiceStatus, List<String> invoiceIds,
            PaymentStatus paymentStatus, PaymentMethod paymentType, BigDecimal remainingToInvoice, List<InvoiceRow> invoices,
            List<PaymentDto> payments, boolean onlineReady) {
    }

    // ---------------------------------------------------------------- online (Razorpay)

    public record StartOnline(@NotNull UUID invoiceId, @NotNull @DecimalMin("1") BigDecimal amount) {
    }

    /** What Razorpay's payment window is opened with; amount in the smallest unit (paise). */
    public record Checkout(UUID paymentId, String keyId, String mode, String orderId, long amount, String currency, String brandName,
            String description, String customerName, String customerEmail, String customerPhone) {
    }

    public record VerifyOnline(@NotBlank String orderId, @NotBlank String paymentId, @NotBlank String signature) {
    }

    public record FailOnline(@Size(max = 500) String reason, @Size(max = 60) String paymentId, Boolean cancelled) {

        public boolean closed() {
            return Boolean.TRUE.equals(cancelled);
        }
    }
}
