/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.FinanceDtos.CancelRequest;
import com.moviq.backend.dto.FinanceDtos.Checkout;
import com.moviq.backend.dto.FinanceDtos.FailOnline;
import com.moviq.backend.dto.FinanceDtos.InvoiceDetail;
import com.moviq.backend.dto.FinanceDtos.InvoiceDraft;
import com.moviq.backend.dto.FinanceDtos.InvoiceRequest;
import com.moviq.backend.dto.FinanceDtos.InvoiceRow;
import com.moviq.backend.dto.FinanceDtos.PaymentDto;
import com.moviq.backend.dto.FinanceDtos.PaymentRequest;
import com.moviq.backend.dto.FinanceDtos.RefundRequest;
import com.moviq.backend.dto.FinanceDtos.StartOnline;
import com.moviq.backend.dto.FinanceDtos.VerifyOnline;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.entity.InvoiceDocStatus;
import com.moviq.backend.entity.PaymentMethod;
import com.moviq.backend.entity.PaymentRecordStatus;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.FinanceService;
import com.moviq.backend.service.FinanceService.Download;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Finance: invoices (generated, uploaded, PDFs, documents), payments, refunds, receipts and online payment (Razorpay). */
@Tag(name = "Finance")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class FinanceController {

    private final FinanceService service;

    // ---------------------------------------------------------------- invoices

    @GetMapping("/invoices")
    @Checkpoint({Menus.INVOICES})
    public PageResponse<InvoiceRow> invoices(@RequestParam(required = false) String q, @RequestParam(required = false) InvoiceDocStatus status,
            @RequestParam(required = false) UUID bookingId, @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) Boolean overdue, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String sort) {
        return service.listInvoices(q, status, bookingId, customerId, overdue, PageRequests.of(page, size, sort, "-invoiceDate"));
    }

    @GetMapping("/invoices/{id}")
    @Checkpoint({Menus.INVOICES, Menus.BOOKINGS})
    public InvoiceDetail invoice(@PathVariable UUID id) {
        return service.invoice(id);
    }

    /** What a new invoice for the booking starts with. */
    @GetMapping("/invoices/draft")
    @Checkpoint({Menus.INVOICE_EDIT})
    public InvoiceDraft draft(@RequestParam UUID bookingId) {
        return service.draft(bookingId);
    }

    @PostMapping("/invoices")
    @Checkpoint({Menus.INVOICE_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public InvoiceDetail create(@Valid @RequestBody InvoiceRequest body) {
        return service.createInvoice(body);
    }

    /** An invoice made elsewhere: its details (JSON part "data") and its document (part "file"). */
    @PostMapping(path = "/invoices/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Checkpoint({Menus.INVOICE_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public InvoiceDetail upload(@Valid @RequestPart("data") InvoiceRequest body, @RequestPart("file") MultipartFile file) {
        return service.uploadInvoice(body, file);
    }

    @PutMapping("/invoices/{id}")
    @Checkpoint({Menus.INVOICE_EDIT})
    public InvoiceDetail update(@PathVariable UUID id, @Valid @RequestBody InvoiceRequest body) {
        return service.updateInvoice(id, body);
    }

    @PostMapping("/invoices/{id}/cancel")
    @Checkpoint({Menus.INVOICE_EDIT})
    public InvoiceDetail cancel(@PathVariable UUID id, @Valid @RequestBody(required = false) CancelRequest body) {
        return service.cancelInvoice(id, body == null ? null : body.reason());
    }

    @PostMapping(path = "/invoices/{id}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Checkpoint({Menus.INVOICE_EDIT})
    public InvoiceDetail addFile(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        return service.addInvoiceFile(id, file);
    }

    /** The invoice's PDF (?download=true to save it rather than view it). */
    @GetMapping("/invoices/{id}/pdf")
    @Checkpoint({Menus.INVOICES, Menus.BOOKINGS})
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id, @RequestParam(defaultValue = "false") boolean download) {
        return file(service.invoicePdf(id), download);
    }

    @GetMapping("/invoices/{id}/files/{fileId}")
    @Checkpoint({Menus.INVOICES, Menus.BOOKINGS})
    public ResponseEntity<byte[]> invoiceFile(@PathVariable UUID id, @PathVariable UUID fileId,
            @RequestParam(defaultValue = "false") boolean download) {
        return file(service.invoiceFile(id, fileId), download);
    }

    // ---------------------------------------------------------------- payments

    @GetMapping("/payments")
    @Checkpoint({Menus.PAYMENTS})
    public PageResponse<PaymentDto> payments(@RequestParam(required = false) String q, @RequestParam(required = false) PaymentRecordStatus status,
            @RequestParam(required = false) String kind, @RequestParam(required = false) PaymentMethod method,
            @RequestParam(required = false) UUID bookingId, @RequestParam(required = false) UUID invoiceId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return service.listPayments(q, status, kind, method, bookingId, invoiceId, PageRequests.of(page, size, sort, "-createdAt"));
    }

    @PostMapping("/payments")
    @Checkpoint({Menus.PAYMENT_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentDto record(@Valid @RequestBody PaymentRequest body) {
        return service.recordPayment(body);
    }

    @PostMapping("/payments/{id}/refund")
    @Checkpoint({Menus.PAYMENT_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentDto refund(@PathVariable UUID id, @Valid @RequestBody RefundRequest body) {
        return service.refund(id, body);
    }

    @PostMapping(path = "/payments/{id}/receipts", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Checkpoint({Menus.PAYMENT_EDIT})
    public PaymentDto addReceipt(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        return service.addReceipt(id, file);
    }

    @GetMapping("/payments/{id}/receipts/{receiptId}")
    @Checkpoint({Menus.PAYMENTS, Menus.BOOKINGS})
    public ResponseEntity<byte[]> receipt(@PathVariable UUID id, @PathVariable UUID receiptId,
            @RequestParam(defaultValue = "false") boolean download) {
        return file(service.receipt(id, receiptId), download);
    }

    // ---------------------------------------------------------------- online (Razorpay); customers pay their own invoices

    @PostMapping("/payments/online")
    @Checkpoint({Menus.PAY_ONLINE, Menus.INVOICES})
    public Checkout startOnline(@Valid @RequestBody StartOnline body) {
        return service.startOnline(body);
    }

    @PostMapping("/payments/{id}/online/verify")
    @Checkpoint({Menus.PAY_ONLINE, Menus.INVOICES})
    public PaymentDto verify(@PathVariable UUID id, @Valid @RequestBody VerifyOnline body) {
        return service.verifyOnline(id, body);
    }

    @PostMapping("/payments/{id}/online/fail")
    @Checkpoint({Menus.PAY_ONLINE, Menus.INVOICES})
    public PaymentDto fail(@PathVariable UUID id, @Valid @RequestBody FailOnline body) {
        return service.failOnline(id, body);
    }

    /** Asks Razorpay what became of an online payment not marked paid. */
    @PostMapping("/payments/{id}/online/check")
    @Checkpoint({Menus.PAY_ONLINE, Menus.PAYMENT_EDIT, Menus.INVOICES})
    public PaymentDto check(@PathVariable UUID id) {
        return service.checkOnline(id);
    }

    private static ResponseEntity<byte[]> file(Download d, boolean download) {
        ContentDisposition cd = (download ? ContentDisposition.attachment() : ContentDisposition.inline()).filename(d.fileName()).build();
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store").contentType(MediaType.parseMediaType(d.contentType())).body(d.content());
    }
}
