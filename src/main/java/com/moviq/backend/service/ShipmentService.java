/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.PackagingDtos.StationRef;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.ShipmentDtos.BookingSummary;
import com.moviq.backend.dto.ShipmentDtos.Proof;
import com.moviq.backend.dto.ShipmentDtos.CreateShipment;
import com.moviq.backend.dto.ShipmentDtos.Ref;
import com.moviq.backend.dto.ShipmentDtos.Resolved;
import com.moviq.backend.dto.ShipmentDtos.ScannedItem;
import com.moviq.backend.dto.ShipmentDtos.ShipmentChange;
import com.moviq.backend.dto.ShipmentDtos.ShipmentDetail;
import com.moviq.backend.dto.ShipmentDtos.ShipmentRow;
import com.moviq.backend.dto.ShipmentDtos.StationActivity;
import com.moviq.backend.dto.ShipmentDtos.Update;
import com.moviq.backend.dto.ShipmentDtos.UpdateRequest;
import com.moviq.backend.entity.Booking;
import com.moviq.backend.entity.BookingLine;
import com.moviq.backend.entity.BookingStatus;
import com.moviq.backend.entity.Brand;
import com.moviq.backend.entity.Bundle;
import com.moviq.backend.entity.BundleStatus;
import com.moviq.backend.entity.CargoPackage;
import com.moviq.backend.entity.Crew;
import com.moviq.backend.entity.Fleet;
import com.moviq.backend.entity.PackageStatus;
import com.moviq.backend.entity.Role;
import com.moviq.backend.entity.Shipment;
import com.moviq.backend.entity.ShipmentEvent;
import com.moviq.backend.entity.ShipmentItem;
import com.moviq.backend.entity.ShipmentProof;
import com.moviq.backend.entity.ShipmentStatus;
import com.moviq.backend.entity.Station;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.BookingLineRepository;
import com.moviq.backend.repository.BookingRepository;
import com.moviq.backend.repository.BundleRepository;
import com.moviq.backend.repository.CargoPackageRepository;
import com.moviq.backend.repository.CrewRepository;
import com.moviq.backend.repository.FleetRepository;
import com.moviq.backend.repository.ShipmentEventRepository;
import com.moviq.backend.repository.ShipmentItemRepository;
import com.moviq.backend.repository.ShipmentProofRepository;
import com.moviq.backend.repository.ShipmentRepository;
import com.moviq.backend.repository.StationRepository;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.util.Specs;
import com.moviq.backend.util.Uploads;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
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
import org.springframework.web.multipart.MultipartFile;

/**
 * Shipment management: every confirmed booking has a shipment (SHP-...), carrying the booking's tracking ID. At each
 * station, people add updates (typed in, or after scanning the tracking ID, a package or a bundle barcode): the
 * station, arrival and departure, fleet unit and crew, the status and remarks. Updates are only ever added, never
 * changed or removed; the shipment's status, current station, fleet and crew follow the latest one, and its booking,
 * packages and bundles follow its journey (in transit, delivered, returned). Every update is in the audit log.
 */
@Service
@RequiredArgsConstructor
public class ShipmentService {

    private final ShipmentRepository shipments;
    private final ShipmentEventRepository events;
    private final ShipmentItemRepository items;
    private final BookingRepository bookings;
    private final BookingLineRepository bookingLines;
    private final CargoPackageRepository packages;
    private final BundleRepository bundles;
    private final StationRepository stations;
    private final FleetRepository fleet;
    private final CrewRepository crew;
    private final PackageService packageService;
    private final BundleService bundleService;
    private final BrandAccess brands;
    private final NumberSequenceService numbers;
    private final AuditService audit;
    private final ShipmentProofRepository proofs;

    private static final int MAX_PROOFS = 5;

    // ------------------------------------------------------------------ reading

    @Transactional(readOnly = true)
    public PageResponse<ShipmentRow> list(String q, ShipmentStatus status, UUID stationId, UUID fleetId, Pageable pageable) {
        Specification<Shipment> spec = Specs.<Shipment>textSearch(q, "shipmentNumber", "trackId", "remarks")
                .and(Specs.eq("status", status)).and(Specs.eq("currentStationId", stationId)).and(Specs.eq("fleetId", fleetId));
        Page<Shipment> page = shipments.findAll(spec, pageable);
        Map<UUID, Booking> bk = bookings.findAllById(page.getContent().stream().map(Shipment::getBookingId).toList()).stream()
                .collect(Collectors.toMap(Booking::getId, b -> b));
        Map<UUID, Station> st = stationsOf(page.getContent().stream().map(Shipment::getCurrentStationId).toList());
        Map<UUID, Fleet> fl = fleetOf(page.getContent().stream().map(Shipment::getFleetId).toList());
        Map<UUID, Crew> cr = crewOf(page.getContent().stream().map(Shipment::getCrewId).toList());
        return PageResponse.of(page, s -> {
            Booking b = bk.get(s.getBookingId());
            return new ShipmentRow(s.getId(), s.getBrandId(), s.getShipmentNumber(), s.getTrackId(), s.getBookingId(),
                    b == null ? null : b.getBookingNumber(), b == null ? null : b.getCustomerName(), s.getStatus(),
                    st.get(s.getCurrentStationId()) == null ? null : st.get(s.getCurrentStationId()).getCode(),
                    fl.get(s.getFleetId()) == null ? null : fl.get(s.getFleetId()).getCode(),
                    cr.get(s.getCrewId()) == null ? null : cr.get(s.getCrewId()).getFullName(), s.getStartAt(), s.getLastUpdateAt(),
                    b == null ? null : b.getExpectedDeliveryAt(), s.getCreatedAt());
        });
    }

    @Transactional(readOnly = true)
    public ShipmentDetail get(UUID id) {
        return detail(load(id));
    }

    /** The shipment of a booking, if it has one. */
    @Transactional(readOnly = true)
    public Optional<Shipment> ofBooking(UUID bookingId) {
        return shipments.findByBookingId(bookingId);
    }

    /**
     * What a scanned or typed code points at: a tracking ID, shipment or booking number, or the barcode of a package or
     * bundle on a booking. A QR code's link works too (its last part is read).
     */
    @Transactional(readOnly = true)
    public Resolved resolve(String code) {
        String raw = code == null ? "" : code.trim();
        String c = raw.substring(raw.lastIndexOf('/') + 1).toUpperCase(Locale.ROOT);
        if (c.isEmpty()) {
            throw ApiException.badRequest("Scan or type a code");
        }
        Optional<Shipment> s = shipments.findByTrackIdIgnoreCase(c).or(() -> shipments.findByShipmentNumberIgnoreCase(c))
                .or(() -> bookings.findByBookingNumberIgnoreCase(c).flatMap(b -> shipments.findByBookingId(b.getId())));
        if (s.isPresent()) {
            return new Resolved(detail(s.get()), "SHIPMENT", null);
        }
        Optional<CargoPackage> p = packages.findByPackageCodeIgnoreCase(c);
        if (p.isPresent()) {
            return new Resolved(detail(onBooking(p.get().getBookingId(), "Package " + p.get().getPackageCode())), "PACKAGE", p.get().getPackageCode());
        }
        Optional<Bundle> x = bundles.findByBundleCodeIgnoreCase(c);
        if (x.isPresent()) {
            return new Resolved(detail(onBooking(x.get().getBookingId(), "Bundle " + x.get().getBundleCode())), "BUNDLE", x.get().getBundleCode());
        }
        throw new ResourceNotFoundException("No shipment, package or bundle " + raw + " (in the brands you can see)");
    }

    /** Every update made at a station (its own activity record), newest first. */
    @Transactional(readOnly = true)
    public List<StationActivity> stationLog(UUID stationId, Instant from, Instant to) {
        Station station = stations.findById(stationId).orElseThrow(() -> ResourceNotFoundException.of("Station", stationId));
        Instant end = to == null ? Instant.now().plus(1, ChronoUnit.DAYS) : to;
        Instant start = from == null ? end.minus(30, ChronoUnit.DAYS) : from;
        Specification<ShipmentEvent> spec = Specs.<ShipmentEvent>eq("stationId", station.getId())
                .and((root, query, cb) -> cb.between(root.get("occurredAt"), start, end));
        List<ShipmentEvent> list = events.findAll(spec, PageRequest.of(0, 300, Sort.by(Sort.Direction.DESC, "occurredAt"))).getContent();
        Map<UUID, Shipment> sh = shipments.findAllById(list.stream().map(ShipmentEvent::getShipmentId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Shipment::getId, s -> s));
        Map<UUID, Fleet> fl = fleetOf(list.stream().map(ShipmentEvent::getFleetId).toList());
        Map<UUID, Crew> cr = crewOf(list.stream().map(ShipmentEvent::getCrewId).toList());
        return list.stream().map(e -> new StationActivity(e.getId(), e.getShipmentId(),
                sh.get(e.getShipmentId()) == null ? null : sh.get(e.getShipmentId()).getShipmentNumber(), e.getTrackId(), e.getStatus(),
                e.getArrivalAt(), e.getDepartureAt(), fl.get(e.getFleetId()) == null ? null : fl.get(e.getFleetId()).getCode(),
                cr.get(e.getCrewId()) == null ? null : cr.get(e.getCrewId()).getFullName(), e.getRemarks(), e.getSource(), e.getScannedCode(),
                e.getOccurredAt(), e.getCreatedBy())).toList();
    }

    // ------------------------------------------------------------------ changing

    /** The shipment of a booking whose shipment was just confirmed (status Shipment created). */
    @Transactional
    public Shipment createFor(Booking b, UUID fleetId, UUID crewId, Instant startAt, String remarks) {
        Optional<Shipment> existing = shipments.findByBookingId(b.getId());
        if (existing.isPresent()) {
            return existing.get();
        }
        Shipment s = new Shipment();
        s.setBrandId(b.getBrandId());
        s.setShipmentNumber(numbers.next("SHP", brands.code(b.getBrandId())));
        s.setBookingId(b.getId());
        s.setTrackId(b.getTrackId());
        s.setFleetId(fleetId == null ? null : fleet(fleetId, b.getBrandId()).getId());
        s.setCrewId(crewId == null ? null : crew(crewId, b.getBrandId()).getId());
        s.setStartAt(startAt != null ? startAt : b.getStartAt());
        s.setCurrentStationId(b.getFromStationId());
        s.setStatus(ShipmentStatus.CREATED);
        s.setRemarks(blank(remarks));
        s.setLastUpdateAt(Instant.now());
        Shipment saved = shipments.save(s);
        ShipmentEvent e = event(saved, ShipmentStatus.CREATED, b.getFromStationId(), null, null, saved.getFleetId(), saved.getCrewId(),
                "Shipment created for booking " + b.getBookingNumber(), ShipmentEvent.SYSTEM, null, null, null);
        events.save(e);
        audit.record("SHIPMENT_CREATED", "Shipment", saved.getId(), saved.getShipmentNumber() + " for " + b.getBookingNumber()
                + " (tracking ID " + saved.getTrackId() + ")");
        return saved;
    }

    /** A shipment for a confirmed booking that has none (confirmed before shipments existed). */
    @Transactional
    public ShipmentDetail create(CreateShipment req) {
        Booking b = bookings.findById(req.bookingId()).orElseThrow(() -> ResourceNotFoundException.of("Booking", req.bookingId()));
        if (b.getStatus() != BookingStatus.CONFIRMED) {
            throw ApiException.badRequest("Booking " + b.getBookingNumber() + " is " + word(b.getStatus())
                    + (b.getStatus() == BookingStatus.BOOKED ? "; confirm its shipment first" : "") );
        }
        if (shipments.findByBookingId(b.getId()).isPresent()) {
            throw ApiException.conflict("Booking " + b.getBookingNumber() + " already has a shipment");
        }
        return detail(createFor(b, req.fleetId(), req.crewId(), req.startAt(), req.remarks()));
    }

    /** The fleet unit, crew, start and remarks (the status changes only through station updates). */
    @Transactional
    public ShipmentDetail change(UUID id, ShipmentChange req) {
        Shipment s = load(id);
        if (s.getStatus().finished()) {
            throw ApiException.badRequest("Shipment " + s.getShipmentNumber() + " is " + word(s.getStatus()) + "; it can no longer be changed");
        }
        List<String> changes = new ArrayList<>();
        UUID f = req.fleetId() == null ? null : fleet(req.fleetId(), s.getBrandId()).getId();
        UUID c = req.crewId() == null ? null : crew(req.crewId(), s.getBrandId()).getId();
        if (!Objects.equals(f, s.getFleetId())) {
            changes.add("fleet " + fleetCode(s.getFleetId()) + " → " + fleetCode(f));
        }
        if (!Objects.equals(c, s.getCrewId())) {
            changes.add("crew " + crewName(s.getCrewId()) + " → " + crewName(c));
        }
        if (!Objects.equals(req.startAt(), s.getStartAt())) {
            changes.add("start " + s.getStartAt() + " → " + req.startAt());
        }
        if (!Objects.equals(blank(req.remarks()), s.getRemarks())) {
            changes.add("remarks changed");
        }
        s.setFleetId(f);
        s.setCrewId(c);
        s.setStartAt(req.startAt());
        s.setRemarks(blank(req.remarks()));
        Shipment saved = shipments.save(s);
        Booking b = bookings.findById(s.getBookingId()).orElseThrow();
        b.setCurrentFleetId(f);
        b.setCurrentCrewId(c);
        bookings.save(b);
        if (!changes.isEmpty()) {
            audit.record("SHIPMENT_CHANGED", "Shipment", saved.getId(), saved.getShipmentNumber() + ": " + String.join("; ", changes));
        }
        return detail(saved);
    }

    /** A station update: added to the history (never replacing one), and the shipment, booking and packages follow it. */
    @Transactional
    public ShipmentDetail addUpdate(UUID id, UpdateRequest req) {
        Shipment s = load(id);
        Booking b = bookings.findById(s.getBookingId()).orElseThrow();
        if (s.getStatus().finished()) {
            throw ApiException.badRequest("Shipment " + s.getShipmentNumber() + " is " + word(s.getStatus()) + "; no more updates");
        }
        if (req.status() == ShipmentStatus.CREATED || req.status() == ShipmentStatus.CANCELLED) {
            throw ApiException.badRequest("A station update cannot set " + word(req.status()));
        }
        if (req.status().atStation() && req.stationId() == null) {
            throw ApiException.badRequest("Choose the station for \"" + word(req.status()) + "\"");
        }
        if (req.status() == ShipmentStatus.ARRIVED_AT_STATION && req.departureAt() != null) {
            throw ApiException.badRequest("An arrival has no departure time yet; record the departure as its own update");
        }
        if (req.arrivalAt() != null && req.departureAt() != null && req.departureAt().isBefore(req.arrivalAt())) {
            throw ApiException.badRequest("The departure is before the arrival");
        }
        Instant now = Instant.now();
        Instant arrival = req.arrivalAt() != null ? req.arrivalAt()
                : req.status() == ShipmentStatus.ARRIVED_AT_STATION ? now : null;
        Instant departure = req.departureAt() != null ? req.departureAt()
                : req.status() == ShipmentStatus.DEPARTED_FROM_STATION ? now : null;
        if ((arrival != null && arrival.isAfter(now.plus(10, ChronoUnit.MINUTES))) || (departure != null && departure.isAfter(now.plus(10, ChronoUnit.MINUTES)))) {
            throw ApiException.badRequest("An update records what happened: the arrival or departure cannot be in the future");
        }
        Instant happened = departure != null ? departure : arrival;
        if (happened != null && s.getCreatedAt() != null && happened.isBefore(s.getCreatedAt().minus(1, ChronoUnit.MINUTES))) {
            throw ApiException.badRequest("The arrival or departure is before the shipment was created ("
                    + s.getCreatedAt().truncatedTo(ChronoUnit.MINUTES) + "); a late update keeps its real time, but not an impossible one");
        }
        UUID stationId = req.stationId() == null ? null : station(req.stationId(), s.getBrandId()).getId();
        UUID fleetId = req.fleetId() != null ? fleet(req.fleetId(), s.getBrandId()).getId() : s.getFleetId();
        UUID crewId = req.crewId() != null ? crew(req.crewId(), s.getBrandId()).getId() : s.getCrewId();
        String scanned = blank(req.scannedCode());

        ShipmentEvent e = event(s, req.status(), stationId, arrival, departure, fleetId, crewId, blank(req.remarks()),
                scanned == null ? ShipmentEvent.MANUAL : ShipmentEvent.SCAN, scanned, req.latitude(), req.longitude());
        if (req.status() == ShipmentStatus.DELIVERED) {
            e.setReceivedBy(blank(req.receivedBy()));
        }
        ShipmentEvent savedEvent = events.save(e);
        if (scanned != null) {
            scannedItem(s, savedEvent, scanned);
        }

        ShipmentStatus before = s.getStatus();
        s.setStatus(req.status());
        if (stationId != null) {
            s.setCurrentStationId(stationId);
        }
        s.setFleetId(fleetId);
        s.setCrewId(crewId);
        s.setLastUpdateAt(now);
        if (s.getStartAt() == null && req.status().moving()) {
            s.setStartAt(savedEvent.getOccurredAt());
        }
        if (req.status() == ShipmentStatus.DELIVERED) {
            s.setDeliveredAt(savedEvent.getOccurredAt());
        }
        shipments.save(s);
        follow(b, s, savedEvent);

        Station st = stationId == null ? null : stations.findById(stationId).orElse(null);
        audit.record("SHIPMENT_UPDATE", "Shipment", s.getId(), s.getShipmentNumber() + ": " + word(before) + " → " + word(req.status())
                + (st == null ? "" : " at " + st.getCode()) + (scanned == null ? " (typed in)" : " (scanned " + scanned + ")")
                + (savedEvent.getRemarks() == null ? "" : "; " + savedEvent.getRemarks()));
        return detail(s);
    }

    /** Its booking was cancelled before the shipment moved. */
    @Transactional
    public void bookingCancelled(Booking b, String why) {
        shipments.findByBookingId(b.getId()).ifPresent(s -> {
            if (s.getStatus().moving()) {
                throw ApiException.badRequest("Shipment " + s.getShipmentNumber() + " is " + word(s.getStatus()) + "; the booking can no longer be cancelled");
            }
            s.setStatus(ShipmentStatus.CANCELLED);
            s.setLastUpdateAt(Instant.now());
            shipments.save(s);
            events.save(event(s, ShipmentStatus.CANCELLED, null, null, null, s.getFleetId(), s.getCrewId(), why, ShipmentEvent.SYSTEM, null, null, null));
            audit.record("SHIPMENT_CANCELLED", "Shipment", s.getId(), s.getShipmentNumber() + ": " + why);
        });
    }

    // ------------------------------------------------------------------ proof of delivery

    /** Statuses whose update may carry proof: the delivery itself, a failed attempt, or the return. */
    private static final java.util.Set<ShipmentStatus> PROOF_OF = java.util.EnumSet.of(ShipmentStatus.DELIVERED, ShipmentStatus.DELIVERY_FAILED,
            ShipmentStatus.RETURNED);

    /** A photo or signed note (PDF, PNG or JPEG up to 5 MB) for the update that delivered, failed to deliver or returned the shipment. */
    @Transactional
    public ShipmentDetail addProof(UUID id, UUID eventId, MultipartFile file) {
        Shipment s = load(id);
        ShipmentEvent e = events.findById(eventId).filter(x -> s.getId().equals(x.getShipmentId()))
                .orElseThrow(() -> new ResourceNotFoundException("That update is not on shipment " + s.getShipmentNumber()));
        if (!PROOF_OF.contains(e.getStatus())) {
            throw ApiException.badRequest("Proof of delivery goes with a delivered, delivery failed or returned update, not " + word(e.getStatus()));
        }
        if (proofs.infoFor(s.getId()).stream().filter(p -> p.eventId().equals(eventId)).count() >= MAX_PROOFS) {
            throw ApiException.badRequest("An update keeps at most " + MAX_PROOFS + " proofs");
        }
        byte[] bytes = Uploads.read(file);
        ShipmentProof p = new ShipmentProof();
        p.setBrandId(s.getBrandId());
        p.setShipmentId(s.getId());
        p.setEventId(e.getId());
        p.setFileName(Uploads.safeName(file.getOriginalFilename()));
        p.setContentType(Uploads.contentType(bytes));
        p.setSizeBytes(bytes.length);
        p.setContent(bytes);
        proofs.save(p);
        audit.record("SHIPMENT_PROOF", "Shipment", s.getId(), s.getShipmentNumber() + ": proof of " + word(e.getStatus()) + " added ("
                + p.getFileName() + ")");
        return detail(s);
    }

    /** A proof's file; customers only for their own bookings. */
    @Transactional(readOnly = true)
    public FinanceService.Download proof(UUID id, UUID proofId) {
        Shipment s = load(id);
        Booking b = bookings.findById(s.getBookingId()).orElseThrow();
        CurrentUser me = CurrentUser.get();
        if (me.role() == Role.CUSTOMER && (me.partnerId() == null || !me.partnerId().equals(b.getCustomerId()))) {
            throw new ResourceNotFoundException("Proof not found");
        }
        ShipmentProof p = proofs.findById(proofId).filter(x -> s.getId().equals(x.getShipmentId()))
                .orElseThrow(() -> new ResourceNotFoundException("Proof not found"));
        return new FinanceService.Download(p.getFileName(), p.getContentType(), p.getContent());
    }

    private Map<UUID, List<Proof>> proofsOf(UUID shipmentId) {
        return proofs.infoFor(shipmentId).stream().collect(Collectors.groupingBy(ShipmentProofRepository.ProofInfo::eventId,
                Collectors.mapping(p -> new Proof(p.id(), p.fileName(), p.contentType(), p.sizeBytes(), p.createdAt()), Collectors.toList())));
    }

    // ------------------------------------------------------------------ following the journey

    /** The booking, its packages and bundles follow the shipment: in transit once it moves, then delivered or returned. */
    private void follow(Booking b, Shipment s, ShipmentEvent e) {
        b.setCurrentStationId(s.getCurrentStationId());
        b.setCurrentFleetId(s.getFleetId());
        b.setCurrentCrewId(s.getCrewId());
        BookingStatus next = switch (s.getStatus()) {
            case DELIVERED -> BookingStatus.DELIVERED;
            case RETURNED -> BookingStatus.RETURNED;
            default -> s.getStatus().moving() ? BookingStatus.IN_TRANSIT : b.getStatus();
        };
        if (s.getStatus() == ShipmentStatus.DELIVERED) {
            b.setDeliveredAt(e.getOccurredAt());
        }
        boolean changed = next != b.getStatus();
        b.setStatus(next);
        bookings.save(b);
        if (!changed) {
            return;
        }
        PackageStatus ps = next == BookingStatus.DELIVERED ? PackageStatus.DELIVERED : PackageStatus.IN_TRANSIT;
        BundleStatus bs = next == BookingStatus.DELIVERED ? BundleStatus.DELIVERED : BundleStatus.IN_TRANSIT;
        String note = "Shipment " + s.getShipmentNumber() + ": " + word(s.getStatus());
        for (BookingLine l : bookingLines.findByBookingIdOrderByLineNoAsc(b.getId())) {
            if (l.getBundleId() != null) {
                bundles.findById(l.getBundleId()).ifPresent(x -> {
                    x.setStatus(bs);
                    bundles.save(x);
                    bundleService.note(x, bs.name(), note);
                });
            }
        }
        for (CargoPackage p : packagesOfBooking(b.getId())) {
            p.setStatus(ps);
            packages.save(p);
            packageService.note(p, ps.name(), note);
        }
    }

    private List<CargoPackage> packagesOfBooking(UUID bookingId) {
        return packages.findAll(Specs.<CargoPackage>eq("bookingId", bookingId));
    }

    /** A package or bundle barcode scanned for the update is kept as a scanned item of the shipment. */
    private void scannedItem(Shipment s, ShipmentEvent e, String code) {
        String c = code.substring(code.lastIndexOf('/') + 1).toUpperCase(Locale.ROOT);
        Optional<CargoPackage> p = packages.findByPackageCodeIgnoreCase(c).filter(x -> s.getBookingId().equals(x.getBookingId()));
        Optional<Bundle> x = p.isPresent() ? Optional.empty()
                : bundles.findByBundleCodeIgnoreCase(c).filter(y -> s.getBookingId().equals(y.getBookingId()));
        if (p.isEmpty() && x.isEmpty()) {
            return;
        }
        ShipmentItem i = new ShipmentItem();
        i.setBrandId(s.getBrandId());
        i.setShipmentId(s.getId());
        i.setBookingId(s.getBookingId());
        i.setEventId(e.getId());
        i.setItemType(p.isPresent() ? BookingLine.PACKAGE : BookingLine.BUNDLE);
        i.setItemCode(p.map(CargoPackage::getPackageCode).orElseGet(() -> x.get().getBundleCode()));
        i.setDescription(p.map(CargoPackage::getDescription).orElseGet(() -> x.map(Bundle::getDescription).orElse(null)));
        i.setStationId(e.getStationId());
        i.setScannedAt(e.getCreatedAt() != null ? e.getCreatedAt() : Instant.now());
        items.save(i);
    }

    // ------------------------------------------------------------------ views and helpers

    private ShipmentDetail detail(Shipment s) {
        Brand brand = brands.brand(s.getBrandId());
        Booking b = bookings.findById(s.getBookingId()).orElseThrow();
        CurrentUser me = CurrentUser.get();
        if (me.role() == Role.CUSTOMER && (me.partnerId() == null || !me.partnerId().equals(b.getCustomerId()))) {
            throw new ResourceNotFoundException("Shipment not found");
        }
        List<ShipmentEvent> evs = events.findByShipmentIdOrderByOccurredAtAscCreatedAtAsc(s.getId());
        List<ShipmentItem> its = items.findByShipmentIdOrderByScannedAtAsc(s.getId());
        Map<UUID, Station> st = stationsOf(Stream.of(Stream.of(s.getCurrentStationId(), b.getFromStationId(), b.getToStationId()),
                evs.stream().map(ShipmentEvent::getStationId), its.stream().map(ShipmentItem::getStationId)).flatMap(x -> x).toList());
        Map<UUID, Fleet> fl = fleetOf(Stream.concat(Stream.of(s.getFleetId()), evs.stream().map(ShipmentEvent::getFleetId)).toList());
        Map<UUID, Crew> cr = crewOf(Stream.concat(Stream.of(s.getCrewId()), evs.stream().map(ShipmentEvent::getCrewId)).toList());
        Map<UUID, List<Proof>> pr = proofsOf(s.getId());
        List<Update> updates = evs.stream().map(e -> new Update(e.getId(), e.getStatus(), ref(st.get(e.getStationId())), e.getArrivalAt(),
                e.getDepartureAt(), fleetRef(fl.get(e.getFleetId())), crewRef(cr.get(e.getCrewId())), e.getRemarks(), e.getSource(),
                e.getScannedCode(), e.getLatitude(), e.getLongitude(), e.getOccurredAt(), e.getCreatedBy(), e.getCreatedAt(), e.getReceivedBy(),
                pr.getOrDefault(e.getId(), List.of()))).toList();
        List<ScannedItem> scanned = its.stream().map(i -> new ScannedItem(i.getId(), i.getItemType(), i.getItemCode(), i.getDescription(),
                st.get(i.getStationId()) == null ? null : st.get(i.getStationId()).getCode(), i.getScannedAt(), i.getCreatedBy())).toList();
        List<String> codes = bookingLines.findByBookingIdOrderByLineNoAsc(b.getId()).stream().map(BookingLine::getCode).toList();
        BookingSummary summary = new BookingSummary(b.getId(), b.getBookingNumber(), b.getStatus(), b.getCustomerName(), b.getReceiverName(),
                b.getReceiverPhone(), b.getReceiverAddress(), ref(st.get(b.getFromStationId())), ref(st.get(b.getToStationId())),
                b.getExpectedDeliveryAt(), b.getPackageCount(), b.getTotalWeightKg(), codes);
        return new ShipmentDetail(s.getId(), s.getBrandId(), brand.getCode(), brand.getName(), s.getShipmentNumber(), s.getTrackId(),
                s.getStatus(), fleetRef(fl.get(s.getFleetId())), crewRef(cr.get(s.getCrewId())), s.getStartAt(), ref(st.get(s.getCurrentStationId())),
                s.getLastUpdateAt(), s.getDeliveredAt(), s.getRemarks(), summary, updates, scanned, s.getCreatedAt(), s.getCreatedBy(),
                !s.getStatus().finished());
    }

    private ShipmentEvent event(Shipment s, ShipmentStatus status, UUID stationId, Instant arrival, Instant departure, UUID fleetId, UUID crewId,
            String remarks, String source, String scanned, Double lat, Double lng) {
        ShipmentEvent e = new ShipmentEvent();
        e.setBrandId(s.getBrandId());
        e.setShipmentId(s.getId());
        e.setBookingId(s.getBookingId());
        e.setTrackId(s.getTrackId());
        e.setStatus(status);
        e.setStationId(stationId);
        e.setArrivalAt(arrival);
        e.setDepartureAt(departure);
        e.setFleetId(fleetId);
        e.setCrewId(crewId);
        e.setOccurredAt(departure != null ? departure : arrival != null ? arrival : Instant.now());
        e.setRemarks(remarks);
        e.setSource(source);
        e.setScannedCode(scanned);
        e.setLatitude(lat);
        e.setLongitude(lng);
        return e;
    }

    private Shipment onBooking(UUID bookingId, String what) {
        if (bookingId == null) {
            throw ApiException.badRequest(what + " is not on a booking yet");
        }
        return shipments.findByBookingId(bookingId).orElseThrow(() -> ApiException.badRequest(what + " is on booking "
                + bookings.findById(bookingId).map(Booking::getBookingNumber).orElse("?") + ", whose shipment is not confirmed yet"));
    }

    private Shipment load(UUID id) {
        return shipments.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Shipment", id));
    }

    private Station station(UUID id, UUID brand) {
        Station s = stations.findById(id).orElseThrow(() -> ApiException.badRequest("Station not found"));
        brands.same(brand, s.getBrandId(), "The station");
        return s;
    }

    private Fleet fleet(UUID id, UUID brand) {
        Fleet f = fleet.findById(id).orElseThrow(() -> ApiException.badRequest("Fleet unit not found"));
        brands.same(brand, f.getBrandId(), "The fleet unit");
        return f;
    }

    private Crew crew(UUID id, UUID brand) {
        Crew c = crew.findById(id).orElseThrow(() -> ApiException.badRequest("Crew member not found"));
        brands.same(brand, c.getBrandId(), "The crew member");
        return c;
    }

    private String fleetCode(UUID id) {
        return id == null ? "—" : fleet.findById(id).map(Fleet::getCode).orElse("?");
    }

    private String crewName(UUID id) {
        return id == null ? "—" : crew.findById(id).map(Crew::getFullName).orElse("?");
    }

    private Map<UUID, Station> stationsOf(Collection<UUID> ids) {
        List<UUID> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        Map<UUID, Station> out = new HashMap<>();
        if (!wanted.isEmpty()) {
            stations.findAllById(wanted).forEach(x -> out.put(x.getId(), x));
        }
        return out;
    }

    private Map<UUID, Fleet> fleetOf(Collection<UUID> ids) {
        List<UUID> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        Map<UUID, Fleet> out = new HashMap<>();
        if (!wanted.isEmpty()) {
            fleet.findAllById(wanted).forEach(x -> out.put(x.getId(), x));
        }
        return out;
    }

    private Map<UUID, Crew> crewOf(Collection<UUID> ids) {
        List<UUID> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        Map<UUID, Crew> out = new HashMap<>();
        if (!wanted.isEmpty()) {
            crew.findAllById(wanted).forEach(x -> out.put(x.getId(), x));
        }
        return out;
    }

    private static StationRef ref(Station s) {
        return s == null ? null : new StationRef(s.getId(), s.getCode(), s.getName(), s.getLatitude(), s.getLongitude());
    }

    private static Ref fleetRef(Fleet f) {
        return f == null ? null : new Ref(f.getId(), f.getCode(), f.getName() != null ? f.getName() : f.getRegistrationNo());
    }

    private static Ref crewRef(Crew c) {
        return c == null ? null : new Ref(c.getId(), c.getCode(), c.getFullName());
    }

    private static String word(Enum<?> s) {
        return s.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
