/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.BookingDtos.BookingDetail;
import com.moviq.backend.dto.BookingDtos.BookingRequest;
import com.moviq.backend.dto.BookingDtos.BookingRow;
import com.moviq.backend.dto.BookingDtos.HistoryDto;
import com.moviq.backend.dto.BookingDtos.Line;
import com.moviq.backend.dto.BookingDtos.Preview;
import com.moviq.backend.dto.BookingDtos.PreviewRequest;
import com.moviq.backend.dto.PackagingDtos.StationRef;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.entity.Booking;
import com.moviq.backend.entity.BookingHistory;
import com.moviq.backend.entity.BookingLine;
import com.moviq.backend.entity.BookingStatus;
import com.moviq.backend.entity.Brand;
import com.moviq.backend.entity.Bundle;
import com.moviq.backend.entity.BundlePackage;
import com.moviq.backend.entity.BundleStatus;
import com.moviq.backend.entity.CargoPackage;
import com.moviq.backend.entity.InvoiceStatus;
import com.moviq.backend.entity.PackageStatus;
import com.moviq.backend.entity.Partner;
import com.moviq.backend.entity.PartnerType;
import com.moviq.backend.entity.PaymentStatus;
import com.moviq.backend.entity.Role;
import com.moviq.backend.entity.Station;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.BookingHistoryRepository;
import com.moviq.backend.repository.BookingLineRepository;
import com.moviq.backend.repository.BookingRepository;
import com.moviq.backend.repository.BundlePackageRepository;
import com.moviq.backend.repository.BundleRepository;
import com.moviq.backend.repository.CargoPackageRepository;
import com.moviq.backend.repository.PartnerRepository;
import com.moviq.backend.repository.StationRepository;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.util.Specs;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.Date;
import java.sql.Timestamp;
import java.text.DecimalFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Booking management: a booking for one customer of packages on their own and whole (closed) bundles. The details
 * come from the records (supplier, consignee, stations, schedule) unless the person types others; the total
 * transportation cost is the sum of the packages' charges. Each booking gets a booking number and its own tracking ID.
 * A package is on one active booking at a time; booked packages and bundles are locked until the booking is changed
 * or cancelled. A booking can be changed until its shipment is confirmed. Its invoice and payment status come from
 * its invoices and payments (Finance).
 */
@Service
@RequiredArgsConstructor
public class BookingService {

    private static final String TRACK_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BookingRepository bookings;
    private final BookingLineRepository lines;
    private final BookingHistoryRepository history;
    private final CargoPackageRepository packages;
    private final BundleRepository bundles;
    private final BundlePackageRepository bundleContents;
    private final PartnerRepository partners;
    private final StationRepository stations;
    private final PackageService packageService;
    private final BundleService bundleService;
    private final BrandAccess brands;
    private final NumberSequenceService numbers;
    private final AuditService audit;
    private final EntityManager em;
    private final ShipmentService shipments;
    private final FinanceService finance;

    // ------------------------------------------------------------------ reading

    @Transactional(readOnly = true)
    public PageResponse<BookingRow> list(String q, BookingStatus status, InvoiceStatus invoiceStatus, PaymentStatus paymentStatus,
            UUID customerId, Pageable pageable) {
        UUID customer = customerId;
        CurrentUser me = CurrentUser.get();
        if (me.role() == Role.CUSTOMER) {
            customer = me.partnerId();
            if (customer == null) {
                return PageResponse.of(Page.empty(pageable), b -> null);
            }
        }
        Specification<Booking> spec = Specs.<Booking>textSearch(q, "bookingNumber", "trackId", "customerName", "receiverName", "supplierName", "remarks")
                .and(Specs.eq("status", status)).and(Specs.eq("invoiceStatus", invoiceStatus)).and(Specs.eq("paymentStatus", paymentStatus))
                .and(Specs.eq("customerId", customer));
        Page<Booking> page = bookings.findAll(spec, pageable);
        Map<UUID, Station> st = stationsOf(page.getContent().stream().flatMap(b -> Stream.of(b.getFromStationId(), b.getToStationId())).toList());
        return PageResponse.of(page, b -> new BookingRow(b.getId(), b.getBrandId(), b.getBookingNumber(), b.getTrackId(), b.getStatus(),
                b.getCustomerName(), b.getReceiverName(), code(st.get(b.getFromStationId())), code(st.get(b.getToStationId())), b.getPackageCount(),
                b.getTotalWeightKg(), b.getTotalCost(), b.getCurrency(), b.getInvoiceStatus(), b.getPaymentStatus(), b.getBookingDate(),
                b.getStartAt(), b.getExpectedDeliveryAt(), b.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public BookingDetail get(UUID id) {
        return detail(load(id));
    }

    /** A booking by its tracking ID or booking number. */
    @Transactional(readOnly = true)
    public BookingDetail byCode(String code) {
        String c = code == null ? "" : code.trim();
        int slash = c.lastIndexOf('/');
        if (slash >= 0) {
            c = c.substring(slash + 1);
        }
        String k = c;
        Booking b = bookings.findByTrackIdIgnoreCase(k).or(() -> bookings.findByBookingNumberIgnoreCase(k))
                .orElseThrow(() -> new ResourceNotFoundException("No booking " + code + " (in the brands you can see)"));
        return detail(mine(b));
    }

    /**
     * What can go on a booking for the customer: their registered packages that are not in a bundle, and closed
     * bundles whose packages are all theirs and not booked. Already on this booking: listed too.
     */
    @Transactional(readOnly = true)
    public List<Line> candidates(UUID customerId, UUID bookingId) {
        Partner customer = partners.findById(customerId).orElseThrow(() -> ApiException.badRequest("Customer not found"));
        List<Line> out = new ArrayList<>();
        Specification<CargoPackage> ps = Specs.<CargoPackage>eq("customerId", customerId).and(Specs.eq("brandId", customer.getBrandId()))
                .and((root, query, cb) -> cb.or(cb.equal(root.get("status"), PackageStatus.REGISTERED),
                        bookingId == null ? cb.disjunction() : cb.equal(root.get("bookingId"), bookingId)));
        List<CargoPackage> loose = packages.findAll(ps, PageRequest.of(0, 200, Sort.by(Sort.Direction.DESC, "createdAt"))).getContent();
        Set<UUID> viaBundles = new LinkedHashSet<>();
        Specification<Bundle> bs = Specs.<Bundle>eq("brandId", customer.getBrandId())
                .and((root, query, cb) -> cb.or(cb.equal(root.get("status"), BundleStatus.CLOSED),
                        bookingId == null ? cb.disjunction() : cb.equal(root.get("bookingId"), bookingId)));
        for (Bundle b : bundles.findAll(bs, PageRequest.of(0, 100, Sort.by(Sort.Direction.DESC, "createdAt"))).getContent()) {
            List<CargoPackage> in = packagesOf(b);
            boolean fits = !in.isEmpty() && in.stream().allMatch(p -> customerId.equals(p.getCustomerId())
                    && (p.getBookingId() == null || p.getBookingId().equals(bookingId)));
            if (fits) {
                out.add(bundleLine(b, in, 0));
                in.forEach(p -> viaBundles.add(p.getId()));
            }
        }
        // registered packages (not in an active bundle), and those on this booking on their own line
        loose.stream().filter(p -> !viaBundles.contains(p.getId()) && (p.getStatus() == PackageStatus.REGISTERED
                || bookingId != null && bookingId.equals(p.getBookingId()) && !inBundleLine(p, bookingId)))
                .forEach(p -> out.add(packageLine(p, 0)));
        return out;
    }

    /** The lines, totals, cost and details a selection would make, before saving. */
    @Transactional(readOnly = true)
    public Preview preview(PreviewRequest req) {
        UUID brand = req.bookingId() != null ? load(req.bookingId()).getBrandId() : brands.brandFor(req.brandId());
        Selection s = select(brand, req.customerId(), req.packageIds(), req.bundleIds(), req.bookingId());
        Defaults d = defaults(s);
        return new Preview(s.lines.stream().map(l -> toLine(l, s)).toList(), s.packageCount(), s.weight(), s.volume(), s.cost(), s.currency,
                d.supplier == null ? null : d.supplier.getId(), d.supplier == null ? null : d.supplier.getName(),
                d.supplier == null ? null : d.supplier.getPhone(), d.supplier == null ? null : d.supplier.getAddress(), d.receiverName,
                d.receiverPhone, d.receiverAddress, d.from, d.to, d.start, d.end, d.notes);
    }

    // ------------------------------------------------------------------ changing

    @Transactional
    public BookingDetail create(BookingRequest req) {
        Booking b = new Booking();
        b.setBrandId(brands.brandFor(req.brandId()));
        Brand brand = brands.brand(b.getBrandId());
        Selection s = select(b.getBrandId(), req.customerId(), req.packageIds(), req.bundleIds(), null);
        apply(b, req, s, brand);
        b.setBookingNumber(numbers.next("BKG", brand.getCode()));
        b.setTrackId(newTrackId(brand.getCode()));
        Booking saved = bookings.save(b);
        saveLines(saved, s);
        for (CargoPackage p : s.loose) {
            book(p, saved);
        }
        for (Bundle x : s.bundles) {
            book(x, s.contents.get(x.getId()), saved);
        }
        String what = "Booked " + s.packageCount() + " package(s)" + describe(s) + " for " + saved.getCustomerName() + "; cost "
                + money(saved.getTotalCost(), saved.getCurrency()) + "; tracking ID " + saved.getTrackId();
        record(saved, "CREATED", what);
        audit.record("BOOKING_ADDED", "Booking", saved.getId(), saved.getBookingNumber() + ": " + what);
        return detail(saved);
    }

    @Transactional
    public BookingDetail update(UUID id, BookingRequest req) {
        Booking b = load(id);
        if (b.getStatus() != BookingStatus.BOOKED) {
            throw ApiException.badRequest("Booking " + b.getBookingNumber() + " is " + word(b.getStatus()) + "; it can no longer be changed");
        }
        if (!b.getCustomerId().equals(req.customerId())) {
            throw ApiException.badRequest("The customer of a booking cannot change; cancel it and book again for the other customer");
        }
        Brand brand = brands.brand(b.getBrandId());
        Map<String, String> before = snapshot(b);
        List<BookingLine> old = lines.findByBookingIdOrderByLineNoAsc(id);
        Selection s = select(b.getBrandId(), req.customerId(), req.packageIds(), req.bundleIds(), id);
        apply(b, req, s, brand);
        Booking saved = bookings.save(b);

        Set<UUID> keepPackages = s.loose.stream().map(CargoPackage::getId).collect(Collectors.toSet());
        Set<UUID> keepBundles = s.bundles.stream().map(Bundle::getId).collect(Collectors.toSet());
        List<String> changes = new ArrayList<>();
        for (BookingLine l : old) {
            if (BookingLine.PACKAGE.equals(l.getLineType()) && !keepPackages.contains(l.getPackageId())) {
                packages.findById(l.getPackageId()).ifPresent(p -> release(p, saved, "taken off"));
                changes.add("removed " + l.getCode());
            } else if (BookingLine.BUNDLE.equals(l.getLineType()) && !keepBundles.contains(l.getBundleId())) {
                bundles.findById(l.getBundleId()).ifPresent(x -> release(x, saved, "taken off"));
                changes.add("removed " + l.getCode());
            }
        }
        Set<UUID> hadPackages = old.stream().map(BookingLine::getPackageId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<UUID> hadBundles = old.stream().map(BookingLine::getBundleId).filter(Objects::nonNull).collect(Collectors.toSet());
        for (CargoPackage p : s.loose) {
            if (!hadPackages.contains(p.getId())) {
                book(p, saved);
                changes.add("added " + p.getPackageCode());
            }
        }
        for (Bundle x : s.bundles) {
            if (!hadBundles.contains(x.getId())) {
                book(x, s.contents.get(x.getId()), saved);
                changes.add("added " + x.getBundleCode());
            }
        }
        lines.deleteByBooking(id);
        saveLines(saved, s);
        Map<String, String> after = snapshot(saved);
        after.forEach((k, v) -> {
            if (!Objects.equals(before.get(k), v)) {
                changes.add(k + ": " + dash(before.get(k)) + " → " + dash(v));
            }
        });
        if (!changes.isEmpty()) {
            String what = String.join("; ", changes);
            record(saved, "UPDATED", what);
            audit.record("BOOKING_CHANGED", "Booking", saved.getId(), saved.getBookingNumber() + ": " + what);
        }
        return detail(saved);
    }

    /** The shipment is confirmed: the booking is locked from now on. */
    @Transactional
    public BookingDetail confirm(UUID id) {
        Booking b = load(id);
        if (b.getStatus() != BookingStatus.BOOKED) {
            throw ApiException.badRequest("Only a booked booking can be confirmed; " + b.getBookingNumber() + " is " + word(b.getStatus()));
        }
        b.setStatus(BookingStatus.CONFIRMED);
        b.setConfirmedAt(Instant.now());
        bookings.save(b);
        com.moviq.backend.entity.Shipment s = shipments.createFor(b, null, null, null, null);
        record(b, "CONFIRMED", "Shipment confirmed; the booking can no longer be changed. Shipment " + s.getShipmentNumber() + " created");
        audit.record("BOOKING_CONFIRMED", "Booking", b.getId(), b.getBookingNumber());
        return detail(b);
    }

    @Transactional
    public BookingDetail cancel(UUID id, String reason) {
        Booking b = load(id);
        if (b.getStatus() != BookingStatus.BOOKED && b.getStatus() != BookingStatus.CONFIRMED) {
            throw ApiException.badRequest("Booking " + b.getBookingNumber() + " is " + word(b.getStatus()) + "; it cannot be cancelled");
        }
        shipments.bookingCancelled(b, blank(reason) == null ? "Booking cancelled" : "Booking cancelled: " + reason.trim());
        b.setStatus(BookingStatus.CANCELLED);
        bookings.save(b);
        for (BookingLine l : lines.findByBookingIdOrderByLineNoAsc(id)) {
            if (l.getPackageId() != null) {
                packages.findById(l.getPackageId()).ifPresent(p -> release(p, b, "booking cancelled"));
            } else if (l.getBundleId() != null) {
                bundles.findById(l.getBundleId()).ifPresent(x -> release(x, b, "booking cancelled"));
            }
        }
        int voided = finance.bookingCancelled(b);
        BigDecimal paid = finance.money(b).totalPaid();
        String why = (blank(reason) == null ? "Cancelled" : "Cancelled: " + reason.trim()) + "; its packages and bundles are free again"
                + (voided > 0 ? "; " + voided + " unpaid invoice(s) cancelled with it" : "")
                + (paid.signum() > 0 ? ". Note: " + money(paid, b.getCurrency()) + " was paid against it (refund it in Finance)" : "");
        record(b, "CANCELLED", why);
        audit.record("BOOKING_CANCELLED", "Booking", b.getId(), b.getBookingNumber() + ": " + why);
        return detail(b);
    }

    // ------------------------------------------------------------------ the selection

    /** The packages and bundles picked, checked and priced. */
    private final class Selection {
        final Partner customer;
        final List<CargoPackage> loose = new ArrayList<>();
        final List<Bundle> bundles = new ArrayList<>();
        final Map<UUID, List<CargoPackage>> contents = new HashMap<>();
        final List<BookingLine> lines = new ArrayList<>();
        String currency;

        Selection(Partner customer) {
            this.customer = customer;
        }

        Stream<CargoPackage> all() {
            return Stream.concat(loose.stream(), bundles.stream().flatMap(x -> contents.get(x.getId()).stream()));
        }

        int packageCount() {
            return (int) all().count();
        }

        BigDecimal weight() {
            return lines.stream().map(BookingLine::getWeightKg).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        BigDecimal volume() {
            return lines.stream().map(BookingLine::getVolumeCbm).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        BigDecimal cost() {
            return lines.stream().map(BookingLine::getCharge).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }

    private Selection select(UUID brand, UUID customerId, List<UUID> packageIds, List<UUID> bundleIds, UUID bookingId) {
        List<UUID> pIds = packageIds == null ? List.of() : packageIds.stream().filter(Objects::nonNull).distinct().toList();
        List<UUID> bIds = bundleIds == null ? List.of() : bundleIds.stream().filter(Objects::nonNull).distinct().toList();
        if (pIds.isEmpty() && bIds.isEmpty()) {
            throw ApiException.badRequest("Add at least one package or bundle to the booking");
        }
        Partner customer = partners.findById(customerId).orElseThrow(() -> ApiException.badRequest("Customer not found"));
        brands.same(brand, customer.getBrandId(), "The customer");
        if (customer.getType() != PartnerType.CUSTOMER) {
            throw ApiException.badRequest(customer.getName() + " is not a customer");
        }
        Selection s = new Selection(customer);
        Set<UUID> seen = new LinkedHashSet<>();
        for (UUID id : bIds) {
            Bundle x = bundles.findById(id).orElseThrow(() -> ApiException.badRequest("Bundle not found"));
            brands.same(brand, x.getBrandId(), "Bundle " + x.getBundleCode());
            boolean mine = bookingId != null && bookingId.equals(x.getBookingId());
            if (!mine) {
                if (x.getStatus() == BundleStatus.OPEN) {
                    throw ApiException.badRequest("Bundle " + x.getBundleCode() + " is open: close it (seal it) before booking it");
                }
                if (x.getStatus() != BundleStatus.CLOSED) {
                    throw ApiException.badRequest("Bundle " + x.getBundleCode() + " is " + x.getStatus().name().toLowerCase().replace('_', ' ')
                            + (x.getBookingId() != null ? " on another booking" : "") + "; it cannot be booked");
                }
            }
            List<CargoPackage> in = packagesOf(x);
            if (in.isEmpty()) {
                throw ApiException.badRequest("Bundle " + x.getBundleCode() + " has no packages");
            }
            for (CargoPackage p : in) {
                checkPackage(p, s, bookingId, "in bundle " + x.getBundleCode());
                if (!seen.add(p.getId())) {
                    throw ApiException.badRequest("Package " + p.getPackageCode() + " is in two of the chosen bundles; a package travels once");
                }
            }
            s.bundles.add(x);
            s.contents.put(x.getId(), in);
            BookingLine l = bundleEntity(x, in);
            currency(s, l.getCurrency(), x.getBundleCode());
            s.lines.add(l);
        }
        for (UUID id : pIds) {
            CargoPackage p = packages.findById(id).orElseThrow(() -> ApiException.badRequest("Package not found"));
            brands.same(brand, p.getBrandId(), "Package " + p.getPackageCode());
            if (!seen.add(p.getId())) {
                throw ApiException.badRequest("Package " + p.getPackageCode() + " is already on the booking in its bundle");
            }
            boolean mine = bookingId != null && bookingId.equals(p.getBookingId()) && !inBundleLine(p, bookingId);
            if (!mine) {
                if (p.getBookingId() != null) {
                    // says which booking holds it
                    checkPackage(p, s, bookingId, null);
                }
                if (p.getStatus() == PackageStatus.BUNDLED) {
                    String where = bundleCodes(p.getId());
                    throw ApiException.badRequest("Package " + p.getPackageCode() + " is in bundle " + where
                            + ": book the bundle, or take the package out of it first");
                }
                if (p.getStatus() != PackageStatus.REGISTERED) {
                    throw ApiException.badRequest("Package " + p.getPackageCode() + " is " + p.getStatus().name().toLowerCase().replace('_', ' ')
                            + "; only registered packages can be booked");
                }
            }
            checkPackage(p, s, bookingId, null);
            s.loose.add(p);
            BookingLine l = packageEntity(p);
            currency(s, l.getCurrency(), p.getPackageCode());
            s.lines.add(l);
        }
        return s;
    }

    private void checkPackage(CargoPackage p, Selection s, UUID bookingId, String where) {
        if (!s.customer.getId().equals(p.getCustomerId())) {
            Partner other = p.getCustomerId() == null ? null : partners.findById(p.getCustomerId()).orElse(null);
            throw ApiException.badRequest("Package " + p.getPackageCode() + (where == null ? "" : " (" + where + ")") + " belongs to "
                    + (other == null ? "another customer" : other.getName()) + ", not " + s.customer.getName() + "; a booking is for one customer");
        }
        if (p.getBookingId() != null && !p.getBookingId().equals(bookingId)) {
            String number = bookings.findById(p.getBookingId()).map(Booking::getBookingNumber).orElse("another booking");
            throw ApiException.conflict("Package " + p.getPackageCode() + (where == null ? "" : " (" + where + ")") + " is already on booking "
                    + number);
        }
    }

    private void currency(Selection s, String c, String what) {
        if (s.currency == null) {
            s.currency = c;
        } else if (!s.currency.equals(c)) {
            throw ApiException.badRequest(what + " is charged in " + c + " and the others in " + s.currency
                    + "; a booking has one currency (re-price the package)");
        }
    }

    /** The details the records give: one supplier, one consignee, the stations and the schedule of the packages. */
    private record Defaults(Partner supplier, String receiverName, String receiverPhone, String receiverAddress, UUID from, UUID to,
            Instant start, Instant end, List<String> notes) {
    }

    private Defaults defaults(Selection s) {
        List<CargoPackage> all = s.all().toList();
        List<String> notes = new ArrayList<>();
        Set<UUID> suppliers = Stream.concat(all.stream().map(CargoPackage::getSupplierId), s.bundles.stream().map(Bundle::getSupplierId))
                .filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        Partner supplier = suppliers.size() == 1 ? partners.findById(suppliers.iterator().next()).orElse(null) : null;
        if (suppliers.size() > 1) {
            notes.add("The packages have " + suppliers.size() + " suppliers: choose the one for the booking");
        }
        Map<String, CargoPackage> consignees = new LinkedHashMap<>();
        all.forEach(p -> consignees.putIfAbsent((p.getConsigneeName() + "|" + p.getConsigneeAddress()).toLowerCase(), p));
        CargoPackage first = consignees.values().stream().findFirst().orElse(null);
        if (consignees.size() > 1) {
            notes.add("The packages go to " + consignees.size() + " consignees: the first is filled in, check the receiver");
        }
        Set<UUID> froms = all.stream().map(CargoPackage::getStartStationId).filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        Set<UUID> tos = all.stream().map(CargoPackage::getDestinationStationId).filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        if (froms.size() > 1 || tos.size() > 1) {
            notes.add("The packages start or end at different stations: the first ones are filled in");
        }
        Instant start = all.stream().map(CargoPackage::getPickupAt).filter(Objects::nonNull).min(Instant::compareTo).orElse(null);
        Instant end = all.stream().map(CargoPackage::getExpectedDeliveryAt).filter(Objects::nonNull).max(Instant::compareTo).orElse(null);
        return new Defaults(supplier, first == null ? null : first.getConsigneeName(), first == null ? null : first.getConsigneePhone(),
                first == null ? null : first.getConsigneeAddress(), froms.stream().findFirst().orElse(null), tos.stream().findFirst().orElse(null),
                start, end, notes);
    }

    /** The booking's details: what the person typed, else what the records give. */
    private void apply(Booking b, BookingRequest req, Selection s, Brand brand) {
        Defaults d = defaults(s);
        b.setCustomerId(s.customer.getId());
        b.setCustomerName(s.customer.getName());
        Partner supplier = req.supplierId() != null ? partners.findById(req.supplierId()).orElseThrow(() -> ApiException.badRequest("Supplier not found"))
                : d.supplier;
        if (supplier != null) {
            brands.same(b.getBrandId(), supplier.getBrandId(), "The supplier");
            if (supplier.getType() != PartnerType.VENDOR) {
                throw ApiException.badRequest(supplier.getName() + " is not a supplier (vendor)");
            }
        }
        b.setSupplierId(supplier == null ? null : supplier.getId());
        b.setSupplierName(pick(req.supplierName(), supplier == null ? null : supplier.getName()));
        b.setSupplierPhone(pick(req.supplierPhone(), supplier == null ? null : supplier.getPhone()));
        b.setSupplierAddress(pick(req.supplierAddress(), supplier == null ? null : join(supplier.getAddress(), supplier.getCity())));
        b.setReceiverName(pick(req.receiverName(), d.receiverName));
        b.setReceiverPhone(pick(req.receiverPhone(), d.receiverPhone));
        b.setReceiverAddress(pick(req.receiverAddress(), d.receiverAddress));
        if (b.getReceiverName() == null || b.getReceiverAddress() == null) {
            throw ApiException.badRequest("Enter the receiver (consignee) name and address");
        }
        b.setFromStationId(station(req.fromStationId() != null ? req.fromStationId() : d.from, b.getBrandId()));
        b.setToStationId(station(req.toStationId() != null ? req.toStationId() : d.to, b.getBrandId()));
        if (b.getFromStationId() != null && b.getFromStationId().equals(b.getToStationId())) {
            throw ApiException.badRequest("The from and to stations are the same");
        }
        b.setBookingDate(req.bookingDate() != null ? req.bookingDate() : b.getBookingDate() != null ? b.getBookingDate() : LocalDate.now(zone(brand)));
        b.setStartAt(req.startAt() != null ? req.startAt() : d.start);
        b.setExpectedDeliveryAt(req.expectedDeliveryAt() != null ? req.expectedDeliveryAt() : d.end);
        if (b.getStartAt() != null && b.getExpectedDeliveryAt() != null && b.getExpectedDeliveryAt().isBefore(b.getStartAt())) {
            throw ApiException.badRequest("The expected delivery is before the shipment start");
        }
        b.setPaymentType(req.paymentType());
        b.setRemarks(blank(req.remarks()));
        b.setPackageCount(s.packageCount());
        b.setTotalWeightKg(s.weight());
        b.setTotalVolumeCbm(s.volume());
        b.setTotalCost(s.cost());
        b.setCurrency(s.currency == null ? brand.getCurrency() : s.currency);
    }

    private void saveLines(Booking b, Selection s) {
        int n = 0;
        for (BookingLine l : s.lines) {
            BookingLine copy = new BookingLine();
            copy.setBrandId(b.getBrandId());
            copy.setBookingId(b.getId());
            copy.setLineNo(++n);
            copy.setLineType(l.getLineType());
            copy.setPackageId(l.getPackageId());
            copy.setBundleId(l.getBundleId());
            copy.setCode(l.getCode());
            copy.setDescription(l.getDescription());
            copy.setPackageCount(l.getPackageCount());
            copy.setWeightKg(l.getWeightKg());
            copy.setVolumeCbm(l.getVolumeCbm());
            copy.setCharge(l.getCharge());
            copy.setCurrency(l.getCurrency());
            lines.save(copy);
        }
    }

    // ------------------------------------------------------------------ booking and releasing packages and bundles

    private void book(CargoPackage p, Booking b) {
        p.setStatus(PackageStatus.BOOKED);
        p.setBookingId(b.getId());
        packages.save(p);
        packageService.note(p, "BOOKED", "Booked on " + b.getBookingNumber() + " (tracking ID " + b.getTrackId() + ")");
    }

    private void book(Bundle x, List<CargoPackage> in, Booking b) {
        x.setStatus(BundleStatus.BOOKED);
        x.setBookingId(b.getId());
        bundles.save(x);
        bundleService.note(x, "BOOKED", "Booked on " + b.getBookingNumber() + " (tracking ID " + b.getTrackId() + ")");
        for (CargoPackage p : in) {
            p.setStatus(PackageStatus.BOOKED);
            p.setBookingId(b.getId());
            packages.save(p);
            packageService.note(p, "BOOKED", "Booked on " + b.getBookingNumber() + " in bundle " + x.getBundleCode());
        }
    }

    private void release(CargoPackage p, Booking b, String why) {
        p.setBookingId(null);
        boolean inBundle = bundleContents.findByPackageId(p.getId()).stream().map(BundlePackage::getBundleId).map(bundles::findById)
                .flatMap(java.util.Optional::stream).anyMatch(x -> x.getStatus().active());
        p.setStatus(inBundle ? PackageStatus.BUNDLED : PackageStatus.REGISTERED);
        packages.save(p);
        packageService.note(p, "UNBOOKED", "Off booking " + b.getBookingNumber() + " (" + why + ")");
    }

    private void release(Bundle x, Booking b, String why) {
        x.setBookingId(null);
        x.setStatus(BundleStatus.CLOSED);
        bundles.save(x);
        bundleService.note(x, "UNBOOKED", "Off booking " + b.getBookingNumber() + " (" + why + "); closed again");
        for (CargoPackage p : packagesOf(x)) {
            if (b.getId().equals(p.getBookingId())) {
                p.setBookingId(null);
                p.setStatus(PackageStatus.BUNDLED);
                packages.save(p);
                packageService.note(p, "UNBOOKED", "Off booking " + b.getBookingNumber() + " with bundle " + x.getBundleCode() + " (" + why + ")");
            }
        }
    }

    // ------------------------------------------------------------------ money

    // ------------------------------------------------------------------ views and helpers

    private BookingDetail detail(Booking b) {
        Brand brand = brands.brand(b.getBrandId());
        Map<UUID, Station> st = stationsOf(Stream.of(b.getFromStationId(), b.getToStationId()).toList());
        List<BookingLine> ls = lines.findByBookingIdOrderByLineNoAsc(b.getId());
        List<Line> lineDtos = ls.stream().map(l -> {
            String status = null;
            List<String> codes = List.of();
            String consignee = null;
            String destination = null;
            if (l.getPackageId() != null) {
                CargoPackage p = packages.findById(l.getPackageId()).orElse(null);
                if (p != null) {
                    status = p.getStatus().name();
                    consignee = p.getConsigneeName();
                    destination = p.getDestination();
                }
            } else if (l.getBundleId() != null) {
                Bundle x = bundles.findById(l.getBundleId()).orElse(null);
                if (x != null) {
                    status = x.getStatus().name();
                    codes = packagesOf(x).stream().map(CargoPackage::getPackageCode).toList();
                }
            }
            return new Line(l.getId(), l.getLineNo(), l.getLineType(), l.getPackageId(), l.getBundleId(), l.getCode(), l.getDescription(),
                    l.getPackageCount(), l.getWeightKg(), l.getVolumeCbm(), l.getCharge(), l.getCurrency(), status, codes, consignee, destination);
        }).toList();
        List<HistoryDto> hist = history.findByBookingIdOrderByOccurredAtDesc(b.getId()).stream().map(h -> new HistoryDto(h.getId(), h.getAction(),
                h.getSummary(), h.getStatus(), h.getTotalCost(), h.getUsername(), h.getOccurredAt())).toList();
        CurrentUser me = CurrentUser.get();
        boolean outsider = me.role() == Role.CUSTOMER;
        com.moviq.backend.entity.Shipment shipment = shipments.ofBooking(b.getId()).orElse(null);
        return new BookingDetail(b.getId(), b.getBrandId(), brand.getCode(), brand.getName(), b.getBookingNumber(), b.getTrackId(), b.getStatus(),
                b.getCustomerId(), b.getCustomerName(), b.getSupplierId(), b.getSupplierName(), b.getSupplierPhone(), b.getSupplierAddress(),
                b.getReceiverName(), b.getReceiverPhone(), b.getReceiverAddress(), ref(st.get(b.getFromStationId())), ref(st.get(b.getToStationId())),
                b.getBookingDate(), b.getStartAt(), b.getExpectedDeliveryAt(), b.getConfirmedAt(), b.getDeliveredAt(), b.getPackageCount(),
                b.getTotalWeightKg(), b.getTotalVolumeCbm(), b.getRemarks(), lineDtos, finance.money(b), hist, b.getCreatedAt(), b.getCreatedBy(),
                b.getUpdatedAt(), b.getUpdatedBy(), shipment == null ? null : shipment.getId(),
                shipment == null ? null : shipment.getShipmentNumber(), shipment == null ? null : shipment.getStatus().name(), !outsider && b.getStatus() == BookingStatus.BOOKED, !outsider && b.getStatus() == BookingStatus.BOOKED,
                !outsider && (b.getStatus() == BookingStatus.BOOKED || b.getStatus() == BookingStatus.CONFIRMED));
    }

    private Line toLine(BookingLine l, Selection s) {
        List<String> codes = l.getBundleId() == null ? List.of() : s.contents.get(l.getBundleId()).stream().map(CargoPackage::getPackageCode).toList();
        CargoPackage p = l.getPackageId() == null ? null : s.loose.stream().filter(x -> x.getId().equals(l.getPackageId())).findFirst().orElse(null);
        return new Line(null, 0, l.getLineType(), l.getPackageId(), l.getBundleId(), l.getCode(), l.getDescription(), l.getPackageCount(),
                l.getWeightKg(), l.getVolumeCbm(), l.getCharge(), l.getCurrency(), null, codes, p == null ? null : p.getConsigneeName(),
                p == null ? null : p.getDestination());
    }

    private Line packageLine(CargoPackage p, int n) {
        BookingLine l = packageEntity(p);
        return new Line(null, n, l.getLineType(), p.getId(), null, l.getCode(), l.getDescription(), 1, l.getWeightKg(), l.getVolumeCbm(),
                l.getCharge(), l.getCurrency(), p.getStatus().name(), List.of(), p.getConsigneeName(), p.getDestination());
    }

    private Line bundleLine(Bundle x, List<CargoPackage> in, int n) {
        BookingLine l = bundleEntity(x, in);
        return new Line(null, n, l.getLineType(), null, x.getId(), l.getCode(), l.getDescription(), l.getPackageCount(), l.getWeightKg(),
                l.getVolumeCbm(), l.getCharge(), l.getCurrency(), x.getStatus().name(), in.stream().map(CargoPackage::getPackageCode).toList(),
                null, null);
    }

    private static BookingLine packageEntity(CargoPackage p) {
        BookingLine l = new BookingLine();
        l.setLineType(BookingLine.PACKAGE);
        l.setPackageId(p.getId());
        l.setCode(p.getPackageCode());
        l.setDescription(p.getDescription() != null ? p.getDescription() : p.getProductCode());
        l.setPackageCount(1);
        l.setWeightKg(nz(p.getWeightKg()));
        l.setVolumeCbm(nz(p.getVolumeCbm()));
        l.setCharge(nz(p.getTotalCharge()));
        l.setCurrency(p.getCurrency());
        return l;
    }

    private static BookingLine bundleEntity(Bundle x, List<CargoPackage> in) {
        BookingLine l = new BookingLine();
        l.setLineType(BookingLine.BUNDLE);
        l.setBundleId(x.getId());
        l.setCode(x.getBundleCode());
        l.setDescription(x.getDescription());
        l.setPackageCount(in.size());
        l.setWeightKg(in.stream().map(p -> nz(p.getWeightKg())).reduce(BigDecimal.ZERO, BigDecimal::add));
        l.setVolumeCbm(in.stream().map(p -> nz(p.getVolumeCbm())).reduce(BigDecimal.ZERO, BigDecimal::add));
        l.setCharge(in.stream().map(p -> nz(p.getTotalCharge())).reduce(BigDecimal.ZERO, BigDecimal::add));
        Set<String> cur = in.stream().map(CargoPackage::getCurrency).collect(Collectors.toSet());
        if (cur.size() > 1) {
            throw ApiException.badRequest("The packages of bundle " + x.getBundleCode() + " are charged in " + String.join(" and ", cur)
                    + "; a booking has one currency (re-price them)");
        }
        l.setCurrency(cur.iterator().next());
        return l;
    }

    private List<CargoPackage> packagesOf(Bundle x) {
        List<UUID> ids = bundleContents.findByBundleIdOrderByCreatedAtAsc(x.getId()).stream().map(BundlePackage::getPackageId).toList();
        Map<UUID, CargoPackage> byId = packages.findAllById(ids).stream().collect(Collectors.toMap(CargoPackage::getId, Function.identity()));
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** The package travels on this booking inside one of its bundles (not on its own line). */
    private boolean inBundleLine(CargoPackage p, UUID bookingId) {
        if (bookingId == null) {
            return false;
        }
        return lines.findByBookingIdOrderByLineNoAsc(bookingId).stream().filter(l -> l.getBundleId() != null)
                .anyMatch(l -> bundleContents.findByBundleIdAndPackageId(l.getBundleId(), p.getId()).isPresent());
    }

    private String bundleCodes(UUID packageId) {
        List<UUID> ids = bundleContents.findByPackageId(packageId).stream().map(BundlePackage::getBundleId).toList();
        return bundles.findAllById(ids).stream().filter(x -> x.getStatus().active()).map(Bundle::getBundleCode).collect(Collectors.joining(", "));
    }

    /**
     * A tracking ID no booking has: TRK, the brand code and nine letters and digits that cannot be misread (no 0/O,
     * 1/I), e.g. TRK-MAIN-7K3M9Q2XP (at most 18 characters with a 4-letter brand code).
     */
    private String newTrackId(String brandCode) {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder("TRK-").append(brandCode.toUpperCase(java.util.Locale.ROOT)).append('-');
            for (int i = 0; i < 9; i++) {
                sb.append(TRACK_ALPHABET.charAt(RANDOM.nextInt(TRACK_ALPHABET.length())));
            }
            String id = sb.toString();
            Number taken = (Number) em.createNativeQuery("select count(*) from {h-schema}booking where track_id = ?1").setParameter(1, id)
                    .getSingleResult();
            if (taken.intValue() == 0) {
                return id;
            }
        }
        throw new IllegalStateException("No free tracking ID found");
    }

    private void record(Booking b, String action, String summary) {
        BookingHistory h = new BookingHistory();
        h.setBrandId(b.getBrandId());
        h.setBookingId(b.getId());
        h.setAction(action);
        h.setSummary(summary.length() > 1000 ? summary.substring(0, 997) + "..." : summary);
        h.setStatus(b.getStatus());
        h.setTotalCost(b.getTotalCost());
        h.setUsername(CurrentUser.get().username());
        h.setOccurredAt(Instant.now());
        history.save(h);
    }

    private Map<String, String> snapshot(Booking b) {
        java.time.format.DateTimeFormatter when = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", java.util.Locale.ENGLISH)
                .withZone(zone(brands.brand(b.getBrandId())));
        Map<UUID, Station> st = stationsOf(Stream.of(b.getFromStationId(), b.getToStationId()).toList());
        Map<String, String> m = new LinkedHashMap<>();
        m.put("Supplier", join(b.getSupplierName(), b.getSupplierPhone(), b.getSupplierAddress()));
        m.put("Receiver", join(b.getReceiverName(), b.getReceiverPhone(), b.getReceiverAddress()));
        m.put("Stations", join(code(st.get(b.getFromStationId())), code(st.get(b.getToStationId()))));
        m.put("Booking date", String.valueOf(b.getBookingDate()));
        m.put("Start", b.getStartAt() == null ? null : when.format(b.getStartAt()));
        m.put("Expected delivery", b.getExpectedDeliveryAt() == null ? null : when.format(b.getExpectedDeliveryAt()));
        m.put("Payment type", b.getPaymentType() == null ? null : b.getPaymentType().name());
        m.put("Remarks", b.getRemarks());
        m.put("Cost", money(b.getTotalCost(), b.getCurrency()));
        return m;
    }

    private String describe(Selection s) {
        List<String> parts = new ArrayList<>();
        if (!s.bundles.isEmpty()) {
            parts.add("bundles " + s.bundles.stream().map(Bundle::getBundleCode).collect(Collectors.joining(", ")));
        }
        if (!s.loose.isEmpty()) {
            parts.add("packages " + s.loose.stream().map(CargoPackage::getPackageCode).collect(Collectors.joining(", ")));
        }
        return parts.isEmpty() ? "" : " (" + String.join("; ", parts) + ")";
    }

    private Booking load(UUID id) {
        return mine(bookings.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Booking", id)));
    }

    /** Customers only reach their own bookings. */
    private static Booking mine(Booking b) {
        CurrentUser me = CurrentUser.get();
        if (me.role() == Role.CUSTOMER && (me.partnerId() == null || !me.partnerId().equals(b.getCustomerId()))) {
            throw new ResourceNotFoundException("Booking not found");
        }
        return b;
    }

    private UUID station(UUID id, UUID brand) {
        if (id == null) {
            return null;
        }
        Station s = stations.findById(id).orElseThrow(() -> ApiException.badRequest("Station not found"));
        brands.same(brand, s.getBrandId(), "The station");
        return s.getId();
    }

    private Map<UUID, Station> stationsOf(Collection<UUID> ids) {
        List<UUID> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        Map<UUID, Station> out = new HashMap<>();
        if (!wanted.isEmpty()) {
            stations.findAllById(wanted).forEach(s -> out.put(s.getId(), s));
        }
        return out;
    }

    private static StationRef ref(Station s) {
        return s == null ? null : new StationRef(s.getId(), s.getCode(), s.getName(), s.getLatitude(), s.getLongitude());
    }

    private static String code(Station s) {
        return s == null ? null : s.getCode();
    }

    private static ZoneId zone(Brand b) {
        try {
            return ZoneId.of(b.getTimeZone() == null ? "Asia/Kolkata" : b.getTimeZone());
        } catch (RuntimeException e) {
            return ZoneId.of("Asia/Kolkata");
        }
    }

    private static String word(BookingStatus s) {
        return s.name().toLowerCase().replace('_', ' ');
    }

    private static String money(BigDecimal v, String currency) {
        return new DecimalFormat("#,##0.00").format(v) + " " + currency;
    }

    private static BigDecimal nz(BigDecimal b) {
        return b == null ? BigDecimal.ZERO : b;
    }

    private static BigDecimal dec(Object o) {
        return o == null ? BigDecimal.ZERO : o instanceof BigDecimal d ? d : new BigDecimal(o.toString());
    }

    private static LocalDate date(Object o) {
        return o == null ? null : o instanceof Date d ? d.toLocalDate() : o instanceof LocalDate l ? l : LocalDate.parse(o.toString());
    }

    private static Instant instant(Object o) {
        return o == null ? null : o instanceof Timestamp t ? t.toInstant() : o instanceof Instant i ? i
                : o instanceof java.time.OffsetDateTime odt ? odt.toInstant() : Instant.parse(o.toString());
    }

    private static String pick(String typed, String fromRecords) {
        return blank(typed) != null ? typed.trim() : fromRecords;
    }

    private static String join(String... parts) {
        String s = Stream.of(parts).filter(Objects::nonNull).filter(x -> !x.isBlank()).collect(Collectors.joining(", "));
        return s.isEmpty() ? null : s;
    }

    private static String dash(String s) {
        return s == null ? "—" : s;
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
