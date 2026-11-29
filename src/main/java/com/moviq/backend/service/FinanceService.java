/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.config.AppProperties;
import com.moviq.backend.dto.FinanceDtos.BookingMoney;
import com.moviq.backend.dto.FinanceDtos.Carried;
import com.moviq.backend.dto.FinanceDtos.Checkout;
import com.moviq.backend.dto.FinanceDtos.FailOnline;
import com.moviq.backend.dto.FinanceDtos.FileDto;
import com.moviq.backend.dto.FinanceDtos.HistoryDto;
import com.moviq.backend.dto.FinanceDtos.InvoiceDetail;
import com.moviq.backend.dto.FinanceDtos.InvoiceDraft;
import com.moviq.backend.dto.FinanceDtos.InvoiceLine;
import com.moviq.backend.dto.FinanceDtos.InvoiceRequest;
import com.moviq.backend.dto.FinanceDtos.InvoiceRow;
import com.moviq.backend.dto.FinanceDtos.PaymentDto;
import com.moviq.backend.dto.FinanceDtos.PaymentRequest;
import com.moviq.backend.dto.FinanceDtos.ReceiptDto;
import com.moviq.backend.dto.FinanceDtos.RefundRequest;
import com.moviq.backend.dto.FinanceDtos.StartOnline;
import com.moviq.backend.dto.FinanceDtos.VerifyOnline;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.entity.Booking;
import com.moviq.backend.entity.BookingLine;
import com.moviq.backend.entity.BookingStatus;
import com.moviq.backend.entity.Brand;
import com.moviq.backend.entity.BrandLogo;
import com.moviq.backend.entity.CargoPackage;
import com.moviq.backend.entity.Invoice;
import com.moviq.backend.entity.InvoiceDocStatus;
import com.moviq.backend.entity.InvoiceFile;
import com.moviq.backend.entity.InvoiceHistory;
import com.moviq.backend.entity.InvoiceItem;
import com.moviq.backend.entity.InvoiceStatus;
import com.moviq.backend.entity.Partner;
import com.moviq.backend.entity.Payment;
import com.moviq.backend.entity.PaymentMethod;
import com.moviq.backend.entity.PaymentReceipt;
import com.moviq.backend.entity.PaymentRecordStatus;
import com.moviq.backend.entity.PaymentStatus;
import com.moviq.backend.entity.Role;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.BusinessRuleException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.BookingLineRepository;
import com.moviq.backend.repository.BookingRepository;
import com.moviq.backend.repository.CargoPackageRepository;
import com.moviq.backend.repository.InvoiceFileRepository;
import com.moviq.backend.repository.InvoiceHistoryRepository;
import com.moviq.backend.repository.InvoiceItemRepository;
import com.moviq.backend.repository.InvoiceRepository;
import com.moviq.backend.repository.PartnerRepository;
import com.moviq.backend.repository.PaymentReceiptRepository;
import com.moviq.backend.repository.BrandLogoRepository;
import com.moviq.backend.repository.PaymentRepository;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.util.Specs;
import com.moviq.backend.util.Uploads;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Finance for bookings. Invoices: a booking may have several (each its own record); a new one starts with the part of
 * the booking not invoiced yet (transport, packing, labour from the packages' charges) plus any additional charge, tax
 * and discount; each issued version is kept as a PDF, and invoices made elsewhere can be uploaded with their document.
 * Payments: several per booking, partial, against an invoice or the booking, by hand or online through the brand's
 * Razorpay account; refunds are records of their own, so no payment is ever changed. After every change the booking's
 * invoice status, invoice IDs, invoiced and paid amounts and payment status are worked out again.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FinanceService {

    private static final BigDecimal CENT = new BigDecimal("0.01");

    private final InvoiceRepository invoices;
    private final InvoiceItemRepository items;
    private final InvoiceHistoryRepository invoiceHistory;
    private final InvoiceFileRepository files;
    private final PaymentRepository payments;
    private final PaymentReceiptRepository receipts;
    private final BookingRepository bookings;
    private final BookingLineRepository bookingLines;
    private final CargoPackageRepository packages;
    private final PartnerRepository partners;
    private final BrandAccess brands;
    private final NumberSequenceService numbers;
    private final AuditService audit;
    private final InvoicePdf pdf;
    private final BrandLogoRepository brandLogos;
    private final RazorpayClient razorpay;
    private final AppProperties props;

    // ================================================================== the booking's money

    /** The booking's invoices, payments and figures (what the booking page shows). */
    @Transactional(readOnly = true)
    public BookingMoney money(Booking b) {
        List<Invoice> invs = invoices.findByBookingIdOrderByInvoiceDateAscInvoiceNumberAsc(b.getId());
        List<Payment> pays = payments.findByBookingIdOrderByCreatedAtAsc(b.getId());
        Figures f = figures(b, invs, pays);
        Map<UUID, String> numbersById = invs.stream().collect(Collectors.toMap(Invoice::getId, Invoice::getInvoiceNumber));
        List<InvoiceRow> rows = invs.stream().map(i -> row(i, b.getBookingNumber())).toList();
        List<PaymentDto> payDtos = paymentDtos(pays, Map.of(b.getId(), b.getBookingNumber()), numbersById);
        return new BookingMoney(b.getTotalCost(), b.getCurrency(), f.invoiced, f.paid, f.refunded, f.outstanding(), f.overpaid(), f.invoiceCount,
                f.paymentCount, f.invoiceStatus, f.invoiceIds, f.paymentStatus, b.getPaymentType(),
                b.getStatus() == BookingStatus.CANCELLED ? BigDecimal.ZERO : b.getTotalCost().subtract(f.covered).max(BigDecimal.ZERO), rows, payDtos,
                razorpay.keysFor(brands.brand(b.getBrandId())).ready());
    }

    /** Works out the booking's invoice and payment figures again and keeps them on it (and on its invoices). */
    @Transactional
    public void refresh(UUID bookingId) {
        Booking b = bookings.findById(bookingId).orElseThrow(() -> ResourceNotFoundException.of("Booking", bookingId));
        List<Invoice> invs = invoices.findByBookingIdOrderByInvoiceDateAscInvoiceNumberAsc(bookingId);
        List<Payment> pays = payments.findByBookingIdOrderByCreatedAtAsc(bookingId);
        // each invoice: what was paid against it, and so its status
        for (Invoice i : invs) {
            BigDecimal paid = paidAgainst(i.getId(), pays);
            i.setAmountPaid(paid);
            if (i.getStatus() != InvoiceDocStatus.CANCELLED) {
                i.setStatus(paid.signum() <= 0 ? InvoiceDocStatus.ISSUED : paid.compareTo(i.getTotal()) >= 0 ? InvoiceDocStatus.PAID : InvoiceDocStatus.PARTIALLY_PAID);
            }
            invoices.save(i);
        }
        Figures f = figures(b, invs, pays);
        b.setInvoiceStatus(f.invoiceStatus);
        b.setInvoiceIds(f.invoiceIds.isEmpty() ? null : String.join(", ", f.invoiceIds));
        b.setInvoicedAmount(f.invoiced);
        b.setInvoiceCount(f.invoiceCount);
        b.setPaidAmount(f.paid);
        b.setPaymentCount(f.paymentCount);
        b.setPaymentStatus(f.paymentStatus);
        bookings.save(b);
    }

    /** The figures of a booking from its invoices and payments. */
    static final class Figures {
        BigDecimal invoiced = BigDecimal.ZERO;
        BigDecimal covered = BigDecimal.ZERO;
        BigDecimal paid = BigDecimal.ZERO;
        BigDecimal refunded = BigDecimal.ZERO;
        int invoiceCount;
        int paymentCount;
        List<String> invoiceIds = new ArrayList<>();
        InvoiceStatus invoiceStatus;
        PaymentStatus paymentStatus;

        BigDecimal outstanding() {
            return invoiced.subtract(paid).max(BigDecimal.ZERO);
        }

        BigDecimal overpaid() {
            return paid.subtract(invoiced).max(BigDecimal.ZERO);
        }
    }

    static Figures figures(Booking b, List<Invoice> invs, List<Payment> pays) {
        Figures f = new Figures();
        boolean anyCancelled = false;
        for (Invoice i : invs) {
            if (i.getStatus().active()) {
                f.invoiced = f.invoiced.add(i.getTotal());
                f.covered = f.covered.add(i.covered());
                f.invoiceCount++;
                f.invoiceIds.add(i.getInvoiceNumber());
            } else {
                anyCancelled = true;
            }
        }
        BigDecimal received = BigDecimal.ZERO;
        for (Payment p : pays) {
            if (p.getStatus() != PaymentRecordStatus.SUCCESS) {
                continue;
            }
            if (p.refund()) {
                f.refunded = f.refunded.add(p.getAmount());
            } else {
                received = received.add(p.getAmount());
                f.paymentCount++;
            }
        }
        // Total paid = successful payments (less what was given back)
        f.paid = received.subtract(f.refunded);
        f.invoiceStatus = f.invoiceCount == 0 ? (anyCancelled ? InvoiceStatus.CANCELLED : InvoiceStatus.NOT_INVOICED)
                : f.covered.compareTo(b.getTotalCost()) >= 0 ? InvoiceStatus.FULLY_INVOICED : InvoiceStatus.PARTIALLY_INVOICED;
        if (received.signum() == 0) {
            f.paymentStatus = PaymentStatus.UNPAID;
        } else if (f.paid.signum() <= 0) {
            f.paymentStatus = PaymentStatus.REFUNDED;
        } else if (f.paid.compareTo(f.invoiced) > 0) {
            f.paymentStatus = PaymentStatus.OVERPAID;
        } else if (f.paid.compareTo(f.invoiced) == 0) {
            f.paymentStatus = PaymentStatus.FULLY_PAID;
        } else {
            f.paymentStatus = PaymentStatus.PARTIALLY_PAID;
        }
        return f;
    }

    private static BigDecimal paidAgainst(UUID invoiceId, List<Payment> pays) {
        Map<UUID, Payment> byId = pays.stream().collect(Collectors.toMap(Payment::getId, p -> p));
        BigDecimal sum = BigDecimal.ZERO;
        for (Payment p : pays) {
            if (p.getStatus() != PaymentRecordStatus.SUCCESS) {
                continue;
            }
            UUID inv = p.refund() ? (byId.get(p.getRefundOf()) == null ? null : byId.get(p.getRefundOf()).getInvoiceId()) : p.getInvoiceId();
            if (invoiceId.equals(inv)) {
                sum = p.refund() ? sum.subtract(p.getAmount()) : sum.add(p.getAmount());
            }
        }
        return sum.max(BigDecimal.ZERO);
    }

    // ================================================================== invoices

    @Transactional(readOnly = true)
    public PageResponse<InvoiceRow> listInvoices(String q, InvoiceDocStatus status, UUID bookingId, UUID customerId, Boolean overdue, Pageable pageable) {
        UUID customer = scopeCustomer(customerId);
        if (customer == NONE) {
            return PageResponse.of(Page.empty(pageable), i -> null);
        }
        Specification<Invoice> spec = Specs.<Invoice>textSearch(q, "invoiceNumber", "externalNumber", "customerName", "notes")
                .and(Specs.eq("status", status)).and(Specs.eq("bookingId", bookingId)).and(Specs.eq("customerId", customer));
        if (Boolean.TRUE.equals(overdue)) {
            spec = spec.and((root, query, cb) -> cb.and(cb.lessThan(root.get("dueDate"), LocalDate.now()),
                    root.get("status").in(InvoiceDocStatus.ISSUED, InvoiceDocStatus.PARTIALLY_PAID)));
        }
        Page<Invoice> page = invoices.findAll(spec, pageable);
        Map<UUID, String> bookingNumbers = bookingNumbers(page.getContent().stream().map(Invoice::getBookingId).toList());
        return PageResponse.of(page, i -> row(i, bookingNumbers.get(i.getBookingId())));
    }

    @Transactional(readOnly = true)
    public InvoiceDetail invoice(UUID id) {
        return detail(loadInvoice(id));
    }

    /** What a new invoice for the booking starts with: the part not invoiced yet. */
    @Transactional(readOnly = true)
    public InvoiceDraft draft(UUID bookingId) {
        Booking b = loadBooking(bookingId);
        if (b.getStatus() == BookingStatus.CANCELLED) {
            throw ApiException.badRequest("Booking " + b.getBookingNumber() + " is cancelled; it cannot be invoiced");
        }
        Brand brand = brands.brand(b.getBrandId());
        List<Invoice> invs = invoices.findByBookingIdOrderByInvoiceDateAscInvoiceNumberAsc(bookingId);
        BigDecimal covered = invs.stream().filter(i -> i.getStatus().active()).map(Invoice::covered).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal remaining = b.getTotalCost().subtract(covered).max(BigDecimal.ZERO);
        List<String> notes = new ArrayList<>();
        BigDecimal transport;
        BigDecimal packing;
        BigDecimal labour;
        if (covered.signum() == 0) {
            // the booking's charges, part by part, from its packages (a rate card's minimum goes with transport)
            List<CargoPackage> ps = packages.findAll(Specs.<CargoPackage>eq("bookingId", bookingId));
            packing = ps.stream().map(p -> nz(p.getPackingCharge())).reduce(BigDecimal.ZERO, BigDecimal::add);
            labour = ps.stream().map(p -> nz(p.getLabourCharge())).reduce(BigDecimal.ZERO, BigDecimal::add);
            transport = b.getTotalCost().subtract(packing).subtract(labour).max(BigDecimal.ZERO);
        } else {
            transport = remaining;
            packing = BigDecimal.ZERO;
            labour = BigDecimal.ZERO;
            notes.add(money(covered, b.getCurrency()) + " of " + money(b.getTotalCost(), b.getCurrency()) + " is invoiced already ("
                    + String.join(", ", invs.stream().filter(i -> i.getStatus().active()).map(Invoice::getInvoiceNumber).toList()) + ")");
        }
        if (remaining.signum() == 0) {
            notes.add("The booking is fully invoiced: a further invoice can carry additional charges only");
        }
        Partner c = partners.findById(b.getCustomerId()).orElse(null);
        LocalDate today = LocalDate.now(zone(brand));
        int terms = c != null && c.getPaymentTermsDays() != null ? c.getPaymentTermsDays() : props.finance().paymentTermsDays();
        return new InvoiceDraft(b.getId(), b.getBookingNumber(), b.getCustomerName(), address(c), c == null ? null : c.getTaxId(), b.getSupplierName(),
                b.getSupplierAddress(), b.getCurrency(), b.getTotalCost(), covered, remaining, transport, packing, labour,
                props.finance().defaultTaxRate(), today, today.plusDays(terms), carried(b), notes);
    }

    @Transactional
    public InvoiceDetail createInvoice(InvoiceRequest req) {
        return create(req, Invoice.GENERATED, null);
    }

    /** An invoice made elsewhere: its own number, the amounts typed in, and its document attached. */
    @Transactional
    public InvoiceDetail uploadInvoice(InvoiceRequest req, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Attach the invoice document (PDF or picture)");
        }
        if (blank(req.externalNumber()) == null) {
            throw ApiException.badRequest("Enter the uploaded invoice's own number");
        }
        return create(req, Invoice.UPLOADED, file);
    }

    private InvoiceDetail create(InvoiceRequest req, String source, MultipartFile file) {
        Booking b = loadBooking(req.bookingId());
        if (b.getStatus() == BookingStatus.CANCELLED) {
            throw ApiException.badRequest("Booking " + b.getBookingNumber() + " is cancelled; it cannot be invoiced");
        }
        byte[] upload = file == null ? null : read(file);
        Brand brand = brands.brand(b.getBrandId());
        Partner c = partners.findById(b.getCustomerId()).orElse(null);
        Invoice i = new Invoice();
        i.setBrandId(b.getBrandId());
        i.setBookingId(b.getId());
        i.setCustomerId(b.getCustomerId());
        i.setCustomerName(b.getCustomerName());
        i.setCustomerAddress(address(c));
        i.setCustomerTaxId(c == null ? null : c.getTaxId());
        i.setCurrency(b.getCurrency());
        i.setSource(source);
        apply(i, req, b, brand, c, null);
        i.setInvoiceNumber(numbers.next("INV", brand.getCode()));
        i.setRevision(1);
        Invoice saved = invoices.save(i);
        saveLines(saved);
        String what = (Invoice.UPLOADED.equals(source) ? "Uploaded invoice " + saved.getExternalNumber() : "Generated") + " for booking "
                + b.getBookingNumber() + ": " + money(saved.getTotal(), saved.getCurrency());
        history(saved, "CREATED", what);
        if (upload != null) {
            storeFile(saved, "UPLOADED", null, file.getOriginalFilename(), contentType(file, upload), upload);
        } else {
            storePdf(saved, brand);
        }
        audit.record("INVOICE_ADDED", "Invoice", saved.getId(), saved.getInvoiceNumber() + ": " + what);
        refresh(b.getId());
        return detail(saved);
    }

    /** Changes an invoice: a new revision (and PDF), the old ones kept. */
    @Transactional
    public InvoiceDetail updateInvoice(UUID id, InvoiceRequest req) {
        Invoice i = loadInvoice(id);
        if (i.getStatus() == InvoiceDocStatus.CANCELLED) {
            throw ApiException.badRequest("Invoice " + i.getInvoiceNumber() + " is cancelled; it can no longer be changed");
        }
        if (!i.getBookingId().equals(req.bookingId())) {
            throw ApiException.badRequest("An invoice stays with its booking");
        }
        Booking b = loadBooking(i.getBookingId());
        Brand brand = brands.brand(b.getBrandId());
        Map<String, String> before = snapshot(i);
        apply(i, req, b, brand, partners.findById(b.getCustomerId()).orElse(null), i.getId());
        if (i.getTotal().compareTo(i.getAmountPaid()) < 0) {
            throw ApiException.badRequest("The new total is less than what was paid against it (" + money(i.getAmountPaid(), i.getCurrency())
                    + "); refund the difference first");
        }
        Map<String, String> after = snapshot(i);
        List<String> changes = new ArrayList<>();
        after.forEach((k, v) -> {
            if (!Objects.equals(before.get(k), v)) {
                changes.add(k + ": " + dash(before.get(k)) + " → " + dash(v));
            }
        });
        if (changes.isEmpty()) {
            return detail(i);
        }
        i.setRevision(i.getRevision() + 1);
        Invoice saved = invoices.save(i);
        items.deleteByInvoice(saved.getId());
        saveLines(saved);
        history(saved, "UPDATED", "Revision " + saved.getRevision() + ": " + String.join("; ", changes));
        if (Invoice.GENERATED.equals(saved.getSource())) {
            storePdf(saved, brand);
        }
        audit.record("INVOICE_CHANGED", "Invoice", saved.getId(), saved.getInvoiceNumber() + " revision " + saved.getRevision() + ": " + String.join("; ", changes));
        refresh(b.getId());
        return detail(saved);
    }

    @Transactional
    public InvoiceDetail cancelInvoice(UUID id, String reason) {
        Invoice i = loadInvoice(id);
        if (i.getStatus() == InvoiceDocStatus.CANCELLED) {
            throw ApiException.badRequest("Invoice " + i.getInvoiceNumber() + " is already cancelled");
        }
        if (i.getAmountPaid().signum() > 0) {
            throw ApiException.badRequest("Invoice " + i.getInvoiceNumber() + " has " + money(i.getAmountPaid(), i.getCurrency())
                    + " paid against it; refund the payments first");
        }
        i.setStatus(InvoiceDocStatus.CANCELLED);
        i.setCancelledReason(blank(reason));
        Invoice saved = invoices.save(i);
        String why = blank(reason) == null ? "Cancelled" : "Cancelled: " + reason.trim();
        history(saved, "CANCELLED", why);
        if (Invoice.GENERATED.equals(saved.getSource())) {
            storePdf(saved, brands.brand(saved.getBrandId()));
        }
        audit.record("INVOICE_CANCELLED", "Invoice", saved.getId(), saved.getInvoiceNumber() + ": " + why);
        refresh(saved.getBookingId());
        return detail(saved);
    }

    /** The booking was cancelled: its unpaid invoices are cancelled with it (paid ones stay, for their refunds). */
    @Transactional
    public int bookingCancelled(Booking b) {
        int n = 0;
        for (Invoice i : invoices.findByBookingIdOrderByInvoiceDateAscInvoiceNumberAsc(b.getId())) {
            if (i.getStatus().active() && i.getAmountPaid().signum() == 0) {
                i.setStatus(InvoiceDocStatus.CANCELLED);
                i.setCancelledReason("Booking " + b.getBookingNumber() + " cancelled");
                invoices.save(i);
                history(i, "CANCELLED", "Cancelled with booking " + b.getBookingNumber());
                if (Invoice.GENERATED.equals(i.getSource())) {
                    storePdf(i, brands.brand(i.getBrandId()));
                }
                n++;
            }
        }
        refresh(b.getId());
        return n;
    }

    /** Attaches a further document (a signed copy, the customer's acknowledgement...). */
    @Transactional
    public InvoiceDetail addInvoiceFile(UUID id, MultipartFile file) {
        Invoice i = loadInvoice(id);
        byte[] bytes = read(file);
        storeFile(i, "UPLOADED", null, file.getOriginalFilename(), contentType(file, bytes), bytes);
        history(i, "FILE_ADDED", "Document attached: " + cut(file.getOriginalFilename(), 150));
        audit.record("INVOICE_FILE_ADDED", "Invoice", i.getId(), i.getInvoiceNumber() + ": " + file.getOriginalFilename());
        return detail(i);
    }

    public record Download(String fileName, String contentType, byte[] content) {
    }

    @Transactional(readOnly = true)
    public Download invoiceFile(UUID invoiceId, UUID fileId) {
        Invoice i = loadInvoice(invoiceId);
        InvoiceFile f = files.findById(fileId).filter(x -> x.getInvoiceId().equals(i.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        return new Download(f.getFileName(), f.getContentType(), f.getContent());
    }

    /** The invoice's current PDF: the latest generated one, or (uploaded invoices) the latest uploaded document. */
    @Transactional
    public Download invoicePdf(UUID invoiceId) {
        Invoice i = loadInvoice(invoiceId);
        List<FileDto> list = fileDtos(List.of(i.getId())).getOrDefault(i.getId(), List.of());
        FileDto pick = list.stream().filter(f -> "GENERATED".equals(f.kind())).findFirst()
                .or(() -> list.stream().findFirst()).orElse(null);
        if (pick == null) {
            InvoiceFile made = storePdf(i, brands.brand(i.getBrandId()));
            return new Download(made.getFileName(), made.getContentType(), made.getContent());
        }
        return invoiceFile(invoiceId, pick.id());
    }

    private void apply(Invoice i, InvoiceRequest req, Booking b, Brand brand, Partner c, UUID self) {
        BigDecimal transport = money2(req.transportCharge());
        BigDecimal packing = money2(req.packingCharge());
        BigDecimal labour = money2(req.labourCharge());
        BigDecimal additional = money2(req.additionalCharge());
        BigDecimal discount = money2(req.discount());
        BigDecimal charges = transport.add(packing).add(labour).add(additional);
        if (charges.signum() <= 0) {
            throw ApiException.badRequest("An invoice needs at least one charge");
        }
        if (discount.compareTo(charges) > 0) {
            throw ApiException.badRequest("The discount is more than the charges");
        }
        if (additional.signum() > 0 && blank(req.additionalLabel()) == null) {
            throw ApiException.badRequest("Say what the additional charge is for");
        }
        // never more of the booking than it costs, across its invoices
        BigDecimal coveredByOthers = invoices.findByBookingIdOrderByInvoiceDateAscInvoiceNumberAsc(b.getId()).stream()
                .filter(x -> x.getStatus().active() && !x.getId().equals(self)).map(Invoice::covered).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal left = b.getTotalCost().subtract(coveredByOthers).max(BigDecimal.ZERO);
        BigDecimal covered = transport.add(packing).add(labour);
        if (covered.subtract(left).compareTo(CENT) >= 0) {
            throw ApiException.badRequest("Only " + money(left, b.getCurrency()) + " of the booking's " + money(b.getTotalCost(), b.getCurrency())
                    + " is left to invoice (transport + packing + labour); put anything more under additional charges");
        }
        LocalDate today = LocalDate.now(zone(brand));
        i.setInvoiceDate(req.invoiceDate() != null ? req.invoiceDate() : i.getInvoiceDate() != null ? i.getInvoiceDate() : today);
        int terms = c != null && c.getPaymentTermsDays() != null ? c.getPaymentTermsDays() : props.finance().paymentTermsDays();
        i.setDueDate(req.dueDate() != null ? req.dueDate() : i.getDueDate() != null ? i.getDueDate() : i.getInvoiceDate().plusDays(terms));
        if (i.getDueDate().isBefore(i.getInvoiceDate())) {
            throw ApiException.badRequest("The payment due date is before the invoice date");
        }
        i.setTransportCharge(transport);
        i.setPackingCharge(packing);
        i.setLabourCharge(labour);
        i.setAdditionalCharge(additional);
        i.setAdditionalLabel(additional.signum() > 0 ? blank(req.additionalLabel()) : null);
        i.setDiscount(discount);
        BigDecimal rate = req.taxRate() == null ? props.finance().defaultTaxRate() : req.taxRate();
        i.setTaxRate(rate.setScale(2, RoundingMode.HALF_UP));
        BigDecimal subtotal = charges.subtract(discount);
        BigDecimal tax = subtotal.multiply(rate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        i.setSubtotal(subtotal);
        i.setTaxAmount(tax);
        i.setTotal(subtotal.add(tax));
        i.setSupplierName(blank(req.supplierName()) != null ? req.supplierName().trim() : i.getSupplierName() != null ? i.getSupplierName() : b.getSupplierName());
        i.setSupplierAddress(blank(req.supplierAddress()) != null ? req.supplierAddress().trim()
                : i.getSupplierAddress() != null ? i.getSupplierAddress() : b.getSupplierAddress());
        i.setExternalNumber(Invoice.UPLOADED.equals(i.getSource()) ? cut(blank(req.externalNumber()), 60) : null);
        i.setNotes(blank(req.notes()));
    }

    private void saveLines(Invoice i) {
        List<String[]> lines = new ArrayList<>();
        if (i.getTransportCharge().signum() > 0) {
            lines.add(new String[] {"TRANSPORT", "Transportation charges", i.getTransportCharge().toPlainString()});
        }
        if (i.getPackingCharge().signum() > 0) {
            lines.add(new String[] {"PACKING", "Packing charges", i.getPackingCharge().toPlainString()});
        }
        if (i.getLabourCharge().signum() > 0) {
            lines.add(new String[] {"LABOUR", "Manual labour charges", i.getLabourCharge().toPlainString()});
        }
        if (i.getAdditionalCharge().signum() > 0) {
            lines.add(new String[] {"ADDITIONAL", "Additional: " + i.getAdditionalLabel(), i.getAdditionalCharge().toPlainString()});
        }
        if (i.getDiscount().signum() > 0) {
            lines.add(new String[] {"DISCOUNT", "Discount", i.getDiscount().negate().toPlainString()});
        }
        int n = 0;
        for (String[] l : lines) {
            InvoiceItem it = new InvoiceItem();
            it.setInvoiceId(i.getId());
            it.setLineNo(++n);
            it.setChargeCode(l[0]);
            it.setDescription(cut(l[1], 300));
            it.setQuantity(BigDecimal.ONE);
            it.setUnitPrice(new BigDecimal(l[2]));
            it.setAmount(new BigDecimal(l[2]));
            items.save(it);
        }
    }

    private InvoiceFile storePdf(Invoice i, Brand brand) {
        items.flush();
        byte[] bytes = pdf.render(detail(i), brand, brandLogos.findByBrandId(brand.getId()).map(BrandLogo::getContent).orElse(null));
        return storeFile(i, "GENERATED", i.getRevision(), i.getInvoiceNumber() + (i.getRevision() > 1 ? "-r" + i.getRevision() : "") + ".pdf",
                "application/pdf", bytes);
    }

    private InvoiceFile storeFile(Invoice i, String kind, Integer revision, String name, String type, byte[] bytes) {
        InvoiceFile f = new InvoiceFile();
        f.setBrandId(i.getBrandId());
        f.setInvoiceId(i.getId());
        f.setKind(kind);
        f.setRevision(revision);
        f.setFileName(cut(safeName(name), 200));
        f.setContentType(type);
        f.setSizeBytes(bytes.length);
        f.setContent(bytes);
        return files.save(f);
    }

    private void history(Invoice i, String action, String summary) {
        InvoiceHistory h = new InvoiceHistory();
        h.setBrandId(i.getBrandId());
        h.setInvoiceId(i.getId());
        h.setAction(action);
        h.setSummary(cut(summary, 1000));
        h.setTotal(i.getTotal());
        h.setStatus(i.getStatus().name());
        h.setUsername(CurrentUser.get().username());
        h.setOccurredAt(Instant.now());
        invoiceHistory.save(h);
    }

    private Map<String, String> snapshot(Invoice i) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("Invoice date", String.valueOf(i.getInvoiceDate()));
        m.put("Due date", String.valueOf(i.getDueDate()));
        m.put("Transport", plain(i.getTransportCharge()));
        m.put("Packing", plain(i.getPackingCharge()));
        m.put("Labour", plain(i.getLabourCharge()));
        m.put("Additional", i.getAdditionalCharge().signum() == 0 ? null : plain(i.getAdditionalCharge()) + " (" + i.getAdditionalLabel() + ")");
        m.put("Discount", plain(i.getDiscount()));
        m.put("Tax %", plain(i.getTaxRate()));
        m.put("Total", money(i.getTotal(), i.getCurrency()));
        m.put("Supplier", i.getSupplierName());
        m.put("Their number", i.getExternalNumber());
        m.put("Notes", i.getNotes());
        return m;
    }

    private InvoiceDetail detail(Invoice i) {
        Booking b = loadBooking(i.getBookingId());
        Brand brand = brands.brand(i.getBrandId());
        List<InvoiceLine> lines = items.findByInvoiceIdOrderByLineNoAsc(i.getId()).stream()
                .map(l -> new InvoiceLine(l.getLineNo(), l.getChargeCode(), l.getDescription(), l.getQuantity(), l.getUnitPrice(), l.getAmount())).toList();
        List<HistoryDto> hist = invoiceHistory.findByInvoiceIdOrderByOccurredAtDesc(i.getId()).stream()
                .map(h -> new HistoryDto(h.getId(), h.getAction(), h.getSummary(), h.getTotal(), h.getStatus(), h.getUsername(), h.getOccurredAt())).toList();
        List<Payment> pays = payments.findByBookingIdOrderByCreatedAtAsc(b.getId()).stream()
                .filter(p -> i.getId().equals(p.getInvoiceId()) || (p.refund() && refundOfInvoice(p, i.getId()))).toList();
        List<PaymentDto> payDtos = paymentDtos(pays, Map.of(b.getId(), b.getBookingNumber()), Map.of(i.getId(), i.getInvoiceNumber()));
        CurrentUser me = CurrentUser.get();
        boolean active = i.getStatus().active();
        return new InvoiceDetail(i.getId(), i.getBrandId(), brand.getCode(), brand.getName(), i.getInvoiceNumber(), i.getExternalNumber(), i.getSource(),
                i.getRevision(), b.getId(), b.getBookingNumber(), b.getTrackId(), b.getStatus(), i.getCustomerId(), i.getCustomerName(),
                i.getCustomerAddress(), i.getCustomerTaxId(), i.getSupplierName(), i.getSupplierAddress(), i.getInvoiceDate(), i.getDueDate(),
                i.getStatus(), overdue(i), i.getCurrency(), i.getTransportCharge(), i.getPackingCharge(), i.getLabourCharge(), i.getAdditionalCharge(),
                i.getAdditionalLabel(), i.getDiscount(), i.getSubtotal(), i.getTaxRate(), i.getTaxAmount(), i.getTotal(), i.getAmountPaid(), i.due(),
                i.getNotes(), i.getCancelledReason(), lines, carried(b), fileDtos(List.of(i.getId())).getOrDefault(i.getId(), List.of()), hist,
                payDtos, i.getCreatedAt(), i.getCreatedBy(), active && me.role() != Role.CUSTOMER,
                active && i.due().signum() > 0 && razorpay.keysFor(brand).ready());
    }

    private boolean refundOfInvoice(Payment refund, UUID invoiceId) {
        return refund.getRefundOf() != null && payments.findById(refund.getRefundOf()).map(p -> invoiceId.equals(p.getInvoiceId())).orElse(false);
    }

    private InvoiceRow row(Invoice i, String bookingNumber) {
        return new InvoiceRow(i.getId(), i.getBrandId(), i.getInvoiceNumber(), i.getExternalNumber(), i.getSource(), i.getBookingId(), bookingNumber,
                i.getCustomerId(), i.getCustomerName(), i.getInvoiceDate(), i.getDueDate(), i.getStatus(), overdue(i), i.getTotal(), i.getAmountPaid(),
                i.due(), i.getCurrency(), i.getRevision(), i.getCreatedAt());
    }

    private static boolean overdue(Invoice i) {
        return (i.getStatus() == InvoiceDocStatus.ISSUED || i.getStatus() == InvoiceDocStatus.PARTIALLY_PAID) && i.getDueDate().isBefore(LocalDate.now());
    }

    private Map<UUID, List<FileDto>> fileDtos(Collection<UUID> invoiceIds) {
        return files.infoFor(invoiceIds).stream().collect(Collectors.groupingBy(com.moviq.backend.repository.InvoiceFileRepository.FileInfo::invoiceId,
                Collectors.mapping(f -> new FileDto(f.id(), f.kind(), f.revision(), f.fileName(), f.contentType(), f.sizeBytes(), f.createdAt(), f.createdBy()),
                        Collectors.toList())));
    }

    private List<Carried> carried(Booking b) {
        return bookingLines.findByBookingIdOrderByLineNoAsc(b.getId()).stream().map(l -> new Carried(BookingLine.BUNDLE.equals(l.getLineType())
                ? "Bundle" : "Package", l.getCode(), l.getDescription(), l.getPackageCount(), l.getWeightKg(), l.getVolumeCbm())).toList();
    }

    // ================================================================== payments

    @Transactional(readOnly = true)
    public PageResponse<PaymentDto> listPayments(String q, PaymentRecordStatus status, String kind, PaymentMethod method, UUID bookingId, UUID invoiceId,
            Pageable pageable) {
        UUID customer = scopeCustomer(null);
        if (customer == NONE) {
            return PageResponse.of(Page.empty(pageable), p -> null);
        }
        Specification<Payment> spec = Specs.<Payment>textSearch(q, "paymentNumber", "reference", "notes", "receivedBy", "razorpayPaymentId")
                .and(Specs.eq("status", status)).and(Specs.eq("kind", blank(kind) == null ? null : kind.toUpperCase(Locale.ROOT)))
                .and(Specs.eq("method", method)).and(Specs.eq("bookingId", bookingId)).and(Specs.eq("invoiceId", invoiceId))
                .and(Specs.eq("customerId", customer));
        Page<Payment> page = payments.findAll(spec, pageable);
        Map<UUID, String> bk = bookingNumbers(page.getContent().stream().map(Payment::getBookingId).toList());
        Map<UUID, String> inv = invoiceNumbers(page.getContent().stream().map(Payment::getInvoiceId).toList());
        List<PaymentDto> dtos = paymentDtos(page.getContent(), bk, inv);
        Map<UUID, PaymentDto> byId = dtos.stream().collect(Collectors.toMap(PaymentDto::id, d -> d));
        return PageResponse.of(page, p -> byId.get(p.getId()));
    }

    /** A payment received by hand (cash, bank transfer, card machine, UPI, cheque): recorded as successful. */
    @Transactional
    public PaymentDto recordPayment(PaymentRequest req) {
        Booking b = loadBooking(req.bookingId());
        if (b.getStatus() == BookingStatus.CANCELLED) {
            throw ApiException.badRequest("Booking " + b.getBookingNumber() + " is cancelled; record refunds only");
        }
        if (req.method() == PaymentMethod.RAZORPAY) {
            throw ApiException.badRequest("Online payments are taken through Razorpay (Pay online), not recorded by hand");
        }
        Invoice inv = req.invoiceId() == null ? null : invoiceOf(b, req.invoiceId());
        Payment p = new Payment();
        p.setBrandId(b.getBrandId());
        p.setKind(Payment.PAYMENT);
        p.setBookingId(b.getId());
        p.setInvoiceId(inv == null ? null : inv.getId());
        p.setCustomerId(b.getCustomerId());
        p.setAmount(money2(req.amount()));
        p.setCurrency(b.getCurrency());
        p.setMethod(req.method());
        p.setStatus(PaymentRecordStatus.SUCCESS);
        p.setReference(cut(blank(req.reference()), 100));
        p.setPaidAt(req.paidAt() != null ? req.paidAt() : Instant.now());
        if (p.getPaidAt().isAfter(Instant.now().plusSeconds(600))) {
            throw ApiException.badRequest("The payment date cannot be in the future");
        }
        p.setNotes(cut(blank(req.remarks()), 500));
        p.setReceivedBy(receiver());
        p.setPaymentNumber(numbers.next("PAY", brands.code(b.getBrandId())));
        Payment saved = payments.save(p);
        audit.record("PAYMENT_RECORDED", "Payment", saved.getId(), saved.getPaymentNumber() + ": " + money(saved.getAmount(), saved.getCurrency()) + " by "
                + word(saved.getMethod()) + " for " + b.getBookingNumber() + (inv == null ? "" : " / " + inv.getInvoiceNumber()));
        refresh(b.getId());
        return paymentDto(saved);
    }

    /** Gives money back: a refund record of its own (through Razorpay for an online payment, if chosen). */
    @Transactional
    public PaymentDto refund(UUID paymentId, RefundRequest req) {
        Payment p = loadPayment(paymentId);
        if (p.refund() || p.getStatus() != PaymentRecordStatus.SUCCESS) {
            throw ApiException.badRequest("Only a successful payment can be refunded");
        }
        BigDecimal refunded = payments.findByRefundOf(p.getId()).stream().filter(r -> r.getStatus() == PaymentRecordStatus.SUCCESS)
                .map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal amount = money2(req.amount());
        BigDecimal left = p.getAmount().subtract(refunded);
        if (amount.compareTo(left) > 0) {
            throw ApiException.badRequest("At most " + money(left, p.getCurrency()) + " of " + p.getPaymentNumber() + " can still be refunded");
        }
        Payment r = new Payment();
        r.setBrandId(p.getBrandId());
        r.setKind(Payment.REFUND);
        r.setRefundOf(p.getId());
        r.setBookingId(p.getBookingId());
        r.setInvoiceId(null);
        r.setCustomerId(p.getCustomerId());
        r.setAmount(amount);
        r.setCurrency(p.getCurrency());
        r.setStatus(PaymentRecordStatus.SUCCESS);
        r.setPaidAt(Instant.now());
        r.setNotes(cut(blank(req.remarks()), 500));
        r.setReceivedBy(receiver());
        if (req.gateway()) {
            if (p.getMethod() != PaymentMethod.RAZORPAY || p.getRazorpayPaymentId() == null) {
                throw ApiException.badRequest("Only an online payment can be refunded through Razorpay; record how the money was given back instead");
            }
            RazorpayClient.Keys keys = razorpay.keysFor(brands.brand(p.getBrandId()));
            RazorpayClient.GatewayRefund gr = razorpay.refund(keys, p.getRazorpayPaymentId(), minor(amount),
                    Map.of("payment", p.getPaymentNumber(), "reason", cut(blank(req.remarks()) == null ? "Refund" : req.remarks(), 200)));
            r.setMethod(PaymentMethod.RAZORPAY);
            r.setReference(gr.id());
            r.setGatewayDetail(cut(p.getGatewayDetail(), 150));
        } else {
            r.setMethod(req.method() == null ? p.getMethod() == PaymentMethod.RAZORPAY ? PaymentMethod.BANK_TRANSFER : p.getMethod() : req.method());
            r.setReference(cut(blank(req.reference()), 100));
        }
        r.setPaymentNumber(numbers.next("RFD", brands.code(p.getBrandId())));
        Payment saved = payments.save(r);
        audit.record("PAYMENT_REFUNDED", "Payment", saved.getId(), saved.getPaymentNumber() + ": " + money(amount, saved.getCurrency()) + " of "
                + p.getPaymentNumber() + (req.gateway() ? " through Razorpay (" + saved.getReference() + ")" : " by " + word(saved.getMethod())));
        refresh(p.getBookingId());
        return paymentDto(saved);
    }

    @Transactional
    public PaymentDto addReceipt(UUID paymentId, MultipartFile file) {
        Payment p = loadPayment(paymentId);
        byte[] bytes = read(file);
        PaymentReceipt r = new PaymentReceipt();
        r.setBrandId(p.getBrandId());
        r.setPaymentId(p.getId());
        r.setFileName(cut(safeName(file.getOriginalFilename()), 200));
        r.setContentType(contentType(file, bytes));
        r.setSizeBytes(bytes.length);
        r.setContent(bytes);
        receipts.save(r);
        audit.record("PAYMENT_RECEIPT_ADDED", "Payment", p.getId(), p.getPaymentNumber() + ": " + file.getOriginalFilename());
        return paymentDto(p);
    }

    @Transactional(readOnly = true)
    public Download receipt(UUID paymentId, UUID receiptId) {
        Payment p = loadPayment(paymentId);
        PaymentReceipt r = receipts.findById(receiptId).filter(x -> x.getPaymentId().equals(p.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Receipt not found"));
        return new Download(r.getFileName(), r.getContentType(), r.getContent());
    }

    // ================================================================== online (Razorpay)

    /** Makes the Razorpay order for an amount of the invoice; the browser then opens the payment window with it. */
    @Transactional
    public Checkout startOnline(StartOnline req) {
        Invoice i = loadInvoice(req.invoiceId());
        if (!i.getStatus().active()) {
            throw ApiException.badRequest("Invoice " + i.getInvoiceNumber() + " is cancelled");
        }
        BigDecimal amount = money2(req.amount());
        if (amount.compareTo(i.due()) > 0) {
            throw ApiException.badRequest("That is more than is still due on " + i.getInvoiceNumber() + " (" + money(i.due(), i.getCurrency()) + ")");
        }
        Booking b = loadBooking(i.getBookingId());
        Brand brand = brands.brand(i.getBrandId());
        RazorpayClient.Keys keys = razorpay.keysFor(brand);
        Map<String, String> notes = new LinkedHashMap<>();
        notes.put("invoice", i.getInvoiceNumber());
        notes.put("booking", b.getBookingNumber());
        notes.put("customer", cut(i.getCustomerName(), 200));
        notes.put("brand", brand.getCode());
        String order = razorpay.createOrder(keys, minor(amount), i.getCurrency(), i.getInvoiceNumber(), notes);
        Payment p = new Payment();
        p.setBrandId(i.getBrandId());
        p.setKind(Payment.PAYMENT);
        p.setBookingId(b.getId());
        p.setInvoiceId(i.getId());
        p.setCustomerId(i.getCustomerId());
        p.setAmount(amount);
        p.setCurrency(i.getCurrency());
        p.setMethod(PaymentMethod.RAZORPAY);
        p.setStatus(PaymentRecordStatus.PENDING);
        p.setRazorpayOrderId(order);
        p.setReceivedBy(receiver());
        p.setPaymentNumber(numbers.next("PAY", brand.getCode()));
        Payment saved = payments.save(p);
        Partner c = partners.findById(i.getCustomerId()).orElse(null);
        return new Checkout(saved.getId(), keys.keyId(), keys.mode(), order, minor(amount), i.getCurrency(), brand.getName(),
                "Invoice " + i.getInvoiceNumber() + " · " + b.getBookingNumber(), i.getCustomerName(), c == null ? null : c.getEmail(),
                c == null ? null : c.getPhone());
    }

    /** The window says it is paid: checked with Razorpay (signature, order, amount), captured if needed, then recorded. */
    @Transactional
    public PaymentDto verifyOnline(UUID paymentId, VerifyOnline body) {
        Payment p = loadPayment(paymentId);
        if (p.getStatus() == PaymentRecordStatus.SUCCESS) {
            if (body.paymentId().equals(p.getRazorpayPaymentId())) {
                return paymentDto(p);
            }
            throw ApiException.conflict("This payment was already made with " + p.getRazorpayPaymentId());
        }
        if (p.getRazorpayOrderId() == null || !p.getRazorpayOrderId().equals(body.orderId())) {
            throw ApiException.badRequest("This payment is for another order");
        }
        RazorpayClient.Keys keys = razorpay.keysFor(brands.brand(p.getBrandId()));
        if (!razorpay.verifySignature(keys, p.getRazorpayOrderId(), body.paymentId(), body.signature())) {
            log.warn("Online payment {}: the signature for {} did not match", p.getPaymentNumber(), body.paymentId());
            throw ApiException.badRequest("The payment could not be verified with Razorpay; use Check with Razorpay on the payment");
        }
        settle(p, razorpay.payment(keys, body.paymentId()), keys);
        return paymentDto(p);
    }

    /** The window was closed, or the card or bank refused it. */
    @Transactional
    public PaymentDto failOnline(UUID paymentId, FailOnline body) {
        Payment p = loadPayment(paymentId);
        if (p.getStatus() == PaymentRecordStatus.PENDING) {
            p.setStatus(body.closed() ? PaymentRecordStatus.CANCELLED : PaymentRecordStatus.FAILED);
            p.setFailure(cut(blank(body.reason()) == null ? (body.closed() ? "The payment window was closed" : "The payment failed") : body.reason().trim(), 500));
            if (blank(body.paymentId()) != null) {
                p.setRazorpayPaymentId(cut(body.paymentId().trim(), 60));
            }
            payments.save(p);
            audit.record("PAYMENT_ONLINE_" + p.getStatus().name(), "Payment", p.getId(), p.getPaymentNumber() + ": " + p.getFailure());
        }
        return paymentDto(p);
    }

    /** Asks Razorpay what became of an order not marked paid (e.g. the browser was closed after paying), and records it. */
    @Transactional
    public PaymentDto checkOnline(UUID paymentId) {
        Payment p = loadPayment(paymentId);
        if (p.getMethod() != PaymentMethod.RAZORPAY || p.getRazorpayOrderId() == null || p.getStatus() == PaymentRecordStatus.SUCCESS || p.refund()) {
            return paymentDto(p);
        }
        RazorpayClient.Keys keys = razorpay.keysFor(brands.brand(p.getBrandId()));
        List<RazorpayClient.GatewayPayment> tries = razorpay.orderPayments(keys, p.getRazorpayOrderId());
        var paid = tries.stream().filter(t -> "captured".equals(t.status()) || "authorized".equals(t.status())).findFirst();
        if (paid.isPresent()) {
            settle(p, razorpay.payment(keys, paid.get().id()), keys);
        } else if (!tries.isEmpty() && p.getStatus() == PaymentRecordStatus.PENDING && "failed".equals(tries.getLast().status())) {
            p.setStatus(PaymentRecordStatus.FAILED);
            p.setRazorpayPaymentId(tries.getLast().id());
            p.setFailure(cut(tries.getLast().errorDescription() == null ? "The payment failed" : tries.getLast().errorDescription(), 500));
            payments.save(p);
        }
        return paymentDto(p);
    }

    private void settle(Payment p, RazorpayClient.GatewayPayment g, RazorpayClient.Keys keys) {
        if (!p.getRazorpayOrderId().equals(g.orderId())) {
            throw ApiException.badRequest("This payment is for another order");
        }
        if (g.amount() != minor(p.getAmount())) {
            log.warn("Online payment {}: Razorpay payment {} is for {}, expected {}", p.getPaymentNumber(), g.id(), g.amount(), minor(p.getAmount()));
            throw ApiException.conflict("Razorpay shows a different amount for this payment; it was not recorded");
        }
        if ("authorized".equals(g.status())) {
            g = razorpay.capture(keys, g.id(), g.amount(), g.currency() == null ? p.getCurrency() : g.currency());
        }
        p.setRazorpayPaymentId(g.id());
        p.setReference(g.id());
        p.setGatewayMethod(cut(g.method(), 20));
        p.setGatewayDetail(cut(g.detail(), 150));
        if ("failed".equals(g.status())) {
            p.setStatus(PaymentRecordStatus.FAILED);
            p.setFailure(cut(g.errorDescription() == null ? "The payment failed" : g.errorDescription(), 500));
            payments.save(p);
            return;
        }
        if (!"captured".equals(g.status())) {
            throw new BusinessRuleException("PAYMENT_PENDING", "Razorpay has not confirmed this payment yet (" + g.status() + "); check again in a minute");
        }
        p.setStatus(PaymentRecordStatus.SUCCESS);
        p.setFailure(null);
        p.setPaidAt(Instant.now());
        payments.save(p);
        audit.record("PAYMENT_ONLINE", "Payment", p.getId(), p.getPaymentNumber() + ": " + money(p.getAmount(), p.getCurrency()) + " paid online ("
                + (g.method() == null ? "Razorpay" : g.method()) + (g.detail() == null ? "" : ", " + g.detail()) + "), Razorpay " + g.id());
        refresh(p.getBookingId());
    }

    // ================================================================== views and helpers

    private PaymentDto paymentDto(Payment p) {
        Booking b = bookings.findById(p.getBookingId()).orElse(null);
        Map<UUID, String> inv = invoiceNumbers(Stream.of(p.getInvoiceId()).toList());
        return paymentDtos(List.of(p), b == null ? Map.of() : Map.of(b.getId(), b.getBookingNumber()), inv).getFirst();
    }

    private List<PaymentDto> paymentDtos(List<Payment> list, Map<UUID, String> bookingNumbers, Map<UUID, String> invoiceNumbers) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = list.stream().map(Payment::getId).toList();
        Map<UUID, List<ReceiptDto>> recs = receipts.infoFor(ids).stream().collect(Collectors.groupingBy(
                com.moviq.backend.repository.PaymentReceiptRepository.ReceiptInfo::paymentId,
                Collectors.mapping(r -> new ReceiptDto(r.id(), r.fileName(), r.contentType(), r.sizeBytes(), r.createdAt(), r.createdBy()), Collectors.toList())));
        Map<UUID, String> customers = new HashMap<>();
        List<UUID> custIds = list.stream().map(Payment::getCustomerId).filter(Objects::nonNull).distinct().toList();
        partners.findAllById(custIds).forEach(c -> customers.put(c.getId(), c.getName()));
        Map<UUID, Payment> origins = new HashMap<>();
        List<UUID> originIds = list.stream().map(Payment::getRefundOf).filter(Objects::nonNull).distinct().toList();
        payments.findAllById(originIds).forEach(o -> origins.put(o.getId(), o));
        return list.stream().map(p -> {
            BigDecimal refunded = p.refund() ? BigDecimal.ZERO : payments.findByRefundOf(p.getId()).stream()
                    .filter(r -> r.getStatus() == PaymentRecordStatus.SUCCESS).map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            Payment origin = p.getRefundOf() == null ? null : origins.get(p.getRefundOf());
            return new PaymentDto(p.getId(), p.getBrandId(), p.getPaymentNumber(), p.getKind(), p.getRefundOf(), origin == null ? null : origin.getPaymentNumber(),
                    p.getBookingId(), bookingNumbers.get(p.getBookingId()), p.getInvoiceId(), p.getInvoiceId() == null ? null : invoiceNumbers.get(p.getInvoiceId()),
                    p.getCustomerId(), customers.get(p.getCustomerId()), p.getAmount(), p.getCurrency(), p.getMethod(), p.getStatus(), p.getReference(),
                    p.getPaidAt(), p.getNotes(), p.getReceivedBy(), p.getFailure(), p.getRazorpayOrderId(), p.getRazorpayPaymentId(), p.getGatewayDetail(),
                    refunded, recs.getOrDefault(p.getId(), List.of()), p.getCreatedAt());
        }).toList();
    }

    private Invoice invoiceOf(Booking b, UUID invoiceId) {
        Invoice i = invoices.findById(invoiceId).orElseThrow(() -> ApiException.badRequest("Invoice not found"));
        if (!i.getBookingId().equals(b.getId())) {
            throw ApiException.badRequest("Invoice " + i.getInvoiceNumber() + " is not for booking " + b.getBookingNumber());
        }
        if (!i.getStatus().active()) {
            throw ApiException.badRequest("Invoice " + i.getInvoiceNumber() + " is cancelled");
        }
        return i;
    }

    /** No customer at all (a customer sign-in without its partner): nothing to see. */
    private static final UUID NONE = new UUID(0, 0);

    /** Customers see their own invoices and payments only. */
    private static UUID scopeCustomer(UUID requested) {
        CurrentUser me = CurrentUser.get();
        if (me.role() == Role.CUSTOMER) {
            return me.partnerId() == null ? NONE : me.partnerId();
        }
        return requested;
    }

    private static void mine(UUID customerId) {
        CurrentUser me = CurrentUser.get();
        if (me.role() == Role.CUSTOMER && (me.partnerId() == null || !me.partnerId().equals(customerId))) {
            throw new ResourceNotFoundException("Not found");
        }
    }

    private Booking loadBooking(UUID id) {
        Booking b = bookings.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Booking", id));
        mine(b.getCustomerId());
        return b;
    }

    private Invoice loadInvoice(UUID id) {
        Invoice i = invoices.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Invoice", id));
        mine(i.getCustomerId());
        return i;
    }

    private Payment loadPayment(UUID id) {
        Payment p = payments.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Payment", id));
        mine(p.getCustomerId());
        return p;
    }

    private Map<UUID, String> bookingNumbers(Collection<UUID> ids) {
        Map<UUID, String> out = new HashMap<>();
        List<UUID> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (!wanted.isEmpty()) {
            bookings.findAllById(wanted).forEach(b -> out.put(b.getId(), b.getBookingNumber()));
        }
        return out;
    }

    private Map<UUID, String> invoiceNumbers(Collection<UUID> ids) {
        Map<UUID, String> out = new HashMap<>();
        List<UUID> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (!wanted.isEmpty()) {
            invoices.findAllById(wanted).forEach(i -> out.put(i.getId(), i.getInvoiceNumber()));
        }
        return out;
    }

    /** PDF, PNG or JPEG up to 5 MB, checked by its first bytes (not just its name). */
    private static byte[] read(MultipartFile file) {
        return Uploads.read(file);
    }

    private static String contentType(MultipartFile f, byte[] bytes) {
        return Uploads.contentType(bytes);
    }

    private static String safeName(String name) {
        return Uploads.safeName(name);
    }

    private String receiver() {
        CurrentUser me = CurrentUser.get();
        return me.fullName() != null ? me.fullName() + " (" + me.username() + ")" : me.username();
    }

    private static String address(Partner c) {
        if (c == null) {
            return null;
        }
        String s = Stream.of(c.getAddress(), c.getCity(), c.getCountry()).filter(Objects::nonNull).filter(x -> !x.isBlank()).collect(Collectors.joining(", "));
        return s.isEmpty() ? null : s;
    }

    private static ZoneId zone(Brand b) {
        try {
            return ZoneId.of(b.getTimeZone() == null ? "Asia/Kolkata" : b.getTimeZone());
        } catch (RuntimeException e) {
            return ZoneId.of("Asia/Kolkata");
        }
    }

    private static long minor(BigDecimal amount) {
        return amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static BigDecimal money2(BigDecimal b) {
        return (b == null ? BigDecimal.ZERO : b).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal nz(BigDecimal b) {
        return b == null ? BigDecimal.ZERO : b;
    }

    static String money(BigDecimal v, String currency) {
        return new DecimalFormat("#,##0.00").format(v == null ? BigDecimal.ZERO : v) + " " + currency;
    }

    private static String plain(BigDecimal b) {
        return b == null ? null : b.stripTrailingZeros().toPlainString();
    }

    private static String word(Enum<?> e) {
        return e.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private static String dash(String s) {
        return s == null ? "—" : s;
    }

    private static String cut(String s, int max) {
        return s == null ? null : s.length() > max ? s.substring(0, max) : s;
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
