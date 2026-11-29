/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.moviq.backend.entity.Booking;
import com.moviq.backend.entity.Invoice;
import com.moviq.backend.entity.InvoiceDocStatus;
import com.moviq.backend.entity.InvoiceStatus;
import com.moviq.backend.entity.Payment;
import com.moviq.backend.entity.PaymentMethod;
import com.moviq.backend.entity.PaymentRecordStatus;
import com.moviq.backend.entity.PaymentStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The booking's invoice and payment figures and statuses, as the requirement defines them. */
class FinanceFiguresTest {

    private final Booking booking = booking("10000");

    @Test
    void nothingYet() {
        var f = FinanceService.figures(booking, List.of(), List.of());
        assertThat(f.invoiceStatus).isEqualTo(InvoiceStatus.NOT_INVOICED);
        assertThat(f.paymentStatus).isEqualTo(PaymentStatus.UNPAID);
        assertThat(f.outstanding()).isEqualByComparingTo("0");
    }

    @Test
    void partOfTheBookingInvoicedThenAll() {
        Invoice a = invoice("6000", "0", "7080");
        var f = FinanceService.figures(booking, List.of(a), List.of());
        assertThat(f.invoiceStatus).isEqualTo(InvoiceStatus.PARTIALLY_INVOICED);
        assertThat(f.invoiceIds).containsExactly(a.getInvoiceNumber());
        Invoice b = invoice("4000", "500", "5310");
        f = FinanceService.figures(booking, List.of(a, b), List.of());
        assertThat(f.invoiceStatus).isEqualTo(InvoiceStatus.FULLY_INVOICED);
        assertThat(f.invoiced).isEqualByComparingTo("12390");
        assertThat(f.invoiceCount).isEqualTo(2);
        assertThat(f.invoiceIds).hasSize(2);
    }

    @Test
    void everyInvoiceCancelled() {
        Invoice a = invoice("6000", "0", "7080");
        a.setStatus(InvoiceDocStatus.CANCELLED);
        var f = FinanceService.figures(booking, List.of(a), List.of());
        assertThat(f.invoiceStatus).isEqualTo(InvoiceStatus.CANCELLED);
        assertThat(f.invoiced).isEqualByComparingTo("0");
    }

    @Test
    void paidAmountsAndOutstanding() {
        Invoice a = invoice("10000", "0", "11800");
        Payment p1 = payment("5000", PaymentRecordStatus.SUCCESS);
        Payment failed = payment("6800", PaymentRecordStatus.FAILED);
        var f = FinanceService.figures(booking, List.of(a), List.of(p1, failed));
        assertThat(f.paid).isEqualByComparingTo("5000");
        assertThat(f.outstanding()).isEqualByComparingTo("6800");
        assertThat(f.paymentStatus).isEqualTo(PaymentStatus.PARTIALLY_PAID);
        assertThat(f.paymentCount).isEqualTo(1);

        Payment p2 = payment("6800", PaymentRecordStatus.SUCCESS);
        f = FinanceService.figures(booking, List.of(a), List.of(p1, failed, p2));
        assertThat(f.paymentStatus).isEqualTo(PaymentStatus.FULLY_PAID);
        assertThat(f.outstanding()).isEqualByComparingTo("0");

        Payment p3 = payment("200", PaymentRecordStatus.SUCCESS);
        f = FinanceService.figures(booking, List.of(a), List.of(p1, p2, p3));
        assertThat(f.paymentStatus).isEqualTo(PaymentStatus.OVERPAID);
        assertThat(f.overpaid()).isEqualByComparingTo("200");
    }

    @Test
    void refundsAreTheirOwnRecords() {
        Invoice a = invoice("10000", "0", "11800");
        Payment p = payment("11800", PaymentRecordStatus.SUCCESS);
        Payment r = payment("11800", PaymentRecordStatus.SUCCESS);
        r.setKind(Payment.REFUND);
        r.setRefundOf(p.getId());
        var f = FinanceService.figures(booking, List.of(a), List.of(p, r));
        assertThat(f.paid).isEqualByComparingTo("0");
        assertThat(f.refunded).isEqualByComparingTo("11800");
        assertThat(f.paymentStatus).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(f.paymentCount).isEqualTo(1);
    }

    private static Booking booking(String cost) {
        Booking b = new Booking();
        b.setId(UUID.randomUUID());
        b.setTotalCost(new BigDecimal(cost));
        b.setCurrency("INR");
        return b;
    }

    private static int seq;

    private static Invoice invoice(String transport, String additional, String total) {
        Invoice i = new Invoice();
        i.setId(UUID.randomUUID());
        i.setInvoiceNumber("INV-MAIN-2026-00000" + (++seq));
        i.setTransportCharge(new BigDecimal(transport));
        i.setAdditionalCharge(new BigDecimal(additional));
        i.setTotal(new BigDecimal(total));
        return i;
    }

    private static Payment payment(String amount, PaymentRecordStatus status) {
        Payment p = new Payment();
        p.setId(UUID.randomUUID());
        p.setAmount(new BigDecimal(amount));
        p.setMethod(PaymentMethod.BANK_TRANSFER);
        p.setStatus(status);
        return p;
    }
}
