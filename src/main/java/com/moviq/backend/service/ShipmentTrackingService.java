/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.ShipmentDtos.Proof;
import com.moviq.backend.dto.TrackDtos.Item;
import com.moviq.backend.dto.TrackDtos.Level;
import com.moviq.backend.dto.TrackDtos.Money;
import com.moviq.backend.dto.TrackDtos.Party;
import com.moviq.backend.dto.TrackDtos.Ref;
import com.moviq.backend.dto.TrackDtos.Scan;
import com.moviq.backend.dto.TrackDtos.TrackView;
import com.moviq.backend.entity.Booking;
import com.moviq.backend.entity.BookingLine;
import com.moviq.backend.entity.Brand;
import com.moviq.backend.entity.Bundle;
import com.moviq.backend.entity.CargoPackage;
import com.moviq.backend.entity.Crew;
import com.moviq.backend.entity.Fleet;
import com.moviq.backend.entity.PackageLeg;
import com.moviq.backend.entity.Role;
import com.moviq.backend.entity.Shipment;
import com.moviq.backend.entity.ShipmentEvent;
import com.moviq.backend.entity.ShipmentItem;
import com.moviq.backend.entity.Station;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.BookingLineRepository;
import com.moviq.backend.repository.BookingRepository;
import com.moviq.backend.repository.BundleRepository;
import com.moviq.backend.repository.CargoPackageRepository;
import com.moviq.backend.repository.CrewRepository;
import com.moviq.backend.repository.FleetRepository;
import com.moviq.backend.repository.PackageLegRepository;
import com.moviq.backend.repository.ShipmentEventRepository;
import com.moviq.backend.repository.ShipmentItemRepository;
import com.moviq.backend.repository.ShipmentProofRepository;
import com.moviq.backend.repository.ShipmentRepository;
import com.moviq.backend.repository.StationRepository;
import com.moviq.backend.security.BrandContext;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.security.Menus;
import com.moviq.backend.security.TenantContext;
import com.moviq.backend.util.Specs;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Shipment tracking: a tracking ID, booking, shipment, package or bundle number (or a QR code's link) finds the
 * booking, and its journey is shown as a timeline from booking to delivery. Staff see everything (money only with a
 * finance menu); customers see their own bookings without internal money, supplier or staff details; the public page
 * finds a booking by its tracking ID only (booking and package numbers run in sequence and could be guessed) and shows
 * the journey with names masked.
 */
@Service
@RequiredArgsConstructor
public class ShipmentTrackingService {

    /** TRK-<brand code, 1 to 4 letters>-<9 characters>. */
    private static final Pattern TRACK_ID = Pattern.compile("TRK-[A-Z]{1,4}-[A-Z0-9]{9}");

    private final BookingRepository bookings;
    private final BookingLineRepository lines;
    private final ShipmentRepository shipments;
    private final ShipmentEventRepository events;
    private final ShipmentItemRepository items;
    private final ShipmentProofRepository proofs;
    private final CargoPackageRepository packages;
    private final BundleRepository bundles;
    private final PackageLegRepository legs;
    private final StationRepository stations;
    private final FleetRepository fleet;
    private final CrewRepository crew;
    private final BrandAccess brands;
    private final MenuAccessService menuAccess;
    private final EntityManager entityManager;
    private final TransactionTemplate tx;

    private record Match(Booking booking, String type, String code) {
    }

    /** Signed in: staff find any booking of the brands they see; customers only their own. */
    @Transactional(readOnly = true)
    public TrackView track(String code) {
        CurrentUser me = CurrentUser.get();
        String c = normalise(code);
        if (c.isEmpty()) {
            throw ApiException.badRequest("Enter a tracking ID, booking, package or bundle number");
        }
        Match m = find(c);
        if (me.role() == Role.CUSTOMER) {
            if (me.partnerId() == null || !me.partnerId().equals(m.booking().getCustomerId())) {
                throw notFound(code);
            }
            return view(m, Level.CUSTOMER, false);
        }
        return view(m, Level.INTERNAL, menuAccess.can(me, Menus.INVOICES, Menus.PAYMENTS));
    }

    /** No sign-in: the tracking ID only, across companies (its company is looked up first, then everything is read as that company). */
    public TrackView publicTrack(String code) {
        String c = normalise(code);
        if (!TRACK_ID.matcher(c).matches()) {
            throw new ResourceNotFoundException("No shipment found for " + code);
        }
        UUID company = TenantContext.callAs(TenantContext.NONE, () -> tx.execute(s -> {
            @SuppressWarnings("unchecked")
            List<Object> rows = entityManager.createNativeQuery("select company_id from {h-schema}booking where upper(track_id) = :t")
                    .setParameter("t", c).getResultList();
            return rows.isEmpty() ? null : (UUID) rows.getFirst();
        }));
        if (company == null) {
            throw new ResourceNotFoundException("No shipment found for " + code);
        }
        return TenantContext.callAs(company, () -> BrandContext.callAs(BrandContext.ALL, () -> tx.execute(s -> {
            Booking b = bookings.findByTrackIdIgnoreCase(c).orElseThrow(() -> new ResourceNotFoundException("No shipment found for " + code));
            return view(new Match(b, "TRACKING_ID", b.getTrackId()), Level.PUBLIC, false);
        })));
    }

    // ------------------------------------------------------------------ finding

    /** A QR code's link works too: its last part is read. */
    static String normalise(String code) {
        String raw = code == null ? "" : code.trim();
        return raw.substring(raw.lastIndexOf('/') + 1).toUpperCase(Locale.ROOT);
    }

    private Match find(String c) {
        Optional<Booking> b = bookings.findByTrackIdIgnoreCase(c);
        if (b.isPresent()) {
            return new Match(b.get(), "TRACKING_ID", b.get().getTrackId());
        }
        b = bookings.findByBookingNumberIgnoreCase(c);
        if (b.isPresent()) {
            return new Match(b.get(), "BOOKING", b.get().getBookingNumber());
        }
        Optional<Shipment> s = shipments.findByShipmentNumberIgnoreCase(c);
        if (s.isPresent()) {
            return new Match(booking(s.get().getBookingId(), c), "SHIPMENT", s.get().getShipmentNumber());
        }
        Optional<CargoPackage> p = packages.findByPackageCodeIgnoreCase(c);
        if (p.isPresent()) {
            if (p.get().getBookingId() == null) {
                throw ApiException.badRequest("Package " + p.get().getPackageCode() + " is not booked yet, so it has no journey to track");
            }
            return new Match(booking(p.get().getBookingId(), c), "PACKAGE", p.get().getPackageCode());
        }
        Optional<Bundle> x = bundles.findByBundleCodeIgnoreCase(c);
        if (x.isPresent()) {
            if (x.get().getBookingId() == null) {
                throw ApiException.badRequest("Bundle " + x.get().getBundleCode() + " is not booked yet, so it has no journey to track");
            }
            return new Match(booking(x.get().getBookingId(), c), "BUNDLE", x.get().getBundleCode());
        }
        throw notFound(c);
    }

    private Booking booking(UUID id, String code) {
        return bookings.findById(id).orElseThrow(() -> notFound(code));
    }

    private static ResourceNotFoundException notFound(String code) {
        return new ResourceNotFoundException("Nothing found for " + code + ". Check the tracking ID, booking, package or bundle number.");
    }

    // ------------------------------------------------------------------ the view

    private TrackView view(Match m, Level level, boolean money) {
        Booking b = m.booking();
        Brand brand = brands.brand(b.getBrandId());
        Shipment s = shipments.findByBookingId(b.getId()).orElse(null);
        List<ShipmentEvent> evs = s == null ? List.of() : events.findByShipmentIdOrderByOccurredAtAscCreatedAtAsc(s.getId());
        List<ShipmentItem> its = s == null ? List.of() : items.findByShipmentIdOrderByScannedAtAsc(s.getId());
        List<BookingLine> ls = lines.findByBookingIdOrderByLineNoAsc(b.getId());
        List<CargoPackage> pks = packages.findAll(Specs.<CargoPackage>eq("bookingId", b.getId()));
        List<TrackTimeline.Planned> plan = plan(pks);

        Map<UUID, Station> st = byId(stations::findAllById, Stream.of(Stream.of(b.getFromStationId(), b.getToStationId(),
                s == null ? null : s.getCurrentStationId()), evs.stream().map(ShipmentEvent::getStationId),
                plan.stream().map(TrackTimeline.Planned::stationId)).flatMap(x -> x).toList(), Station::getId);
        Map<UUID, Fleet> fl = byId(fleet::findAllById, Stream.concat(Stream.of(s == null ? null : s.getFleetId()),
                evs.stream().map(ShipmentEvent::getFleetId)).toList(), Fleet::getId);
        Map<UUID, Crew> cr = byId(crew::findAllById, Stream.concat(Stream.of(s == null ? null : s.getCrewId()),
                evs.stream().map(ShipmentEvent::getCrewId)).toList(), Crew::getId);
        Map<UUID, List<Scan>> scans = its.stream().filter(i -> i.getEventId() != null).collect(Collectors.groupingBy(ShipmentItem::getEventId,
                Collectors.mapping(i -> new Scan(i.getItemType(), i.getItemCode(), i.getDescription(), i.getScannedAt(), i.getCreatedBy()),
                        Collectors.toList())));
        Map<UUID, List<Proof>> pr = s == null ? Map.of() : proofs.infoFor(s.getId()).stream().collect(Collectors.groupingBy(
                ShipmentProofRepository.ProofInfo::eventId,
                Collectors.mapping(p -> new Proof(p.id(), p.fileName(), p.contentType(), p.sizeBytes(), p.createdAt()), Collectors.toList())));

        TrackTimeline t = new TrackTimeline(level, b, s, evs, st, fl, cr, scans, pr, ls, plan, Instant.now());
        boolean internal = level == Level.INTERNAL;
        Fleet curFleet = s == null ? null : fl.get(s.getFleetId());
        Crew curCrew = s == null ? null : cr.get(s.getCrewId());
        Station cur = s == null ? null : st.get(s.getCurrentStationId());
        String mode = pks.stream().map(CargoPackage::getTransferModes).filter(Objects::nonNull).flatMap(x -> Arrays.stream(x.split(",")))
                .map(String::trim).filter(x -> !x.isEmpty()).distinct().collect(Collectors.joining(", "));

        return new TrackView(level, m.type(), m.code(), brand.getName(), brand.getCode(), b.getTrackId(),
                level == Level.PUBLIC ? null : b.getId(), b.getBookingNumber(), level != Level.PUBLIC && s != null ? s.getId() : null,
                s == null ? null : s.getShipmentNumber(), s != null ? s.getStatus().name() : b.getStatus().name(), t.indicator(), t.indicatorNote(),
                name(st.get(b.getFromStationId())), name(st.get(b.getToStationId())), mode.isEmpty() ? null : mode, b.getCreatedAt(),
                b.getExpectedDeliveryAt(), s != null && s.getDeliveredAt() != null ? s.getDeliveredAt() : b.getDeliveredAt(),
                s != null ? s.getLastUpdateAt() : b.getUpdatedAt(), name(cur),
                curFleet == null ? null : new Ref(curFleet.getCode(), curFleet.getName() != null ? curFleet.getName() : curFleet.getRegistrationNo()),
                internal && curCrew != null ? new Ref(curCrew.getCode(), curCrew.getFullName()) : null,
                b.getPackageCount(), b.getTotalWeightKg(), b.getTotalVolumeCbm(), t.route(), t.steps(), items(ls, pks, level),
                parties(b, t, level), money ? money(b) : null, t.finished(), Instant.now());
    }

    /** The packages' route legs, as one list of stations in order with when the shipment should reach each. */
    private List<TrackTimeline.Planned> plan(List<CargoPackage> pks) {
        if (pks.isEmpty()) {
            return List.of();
        }
        List<PackageLeg> longest = List.of();
        Map<UUID, Instant> arrival = new HashMap<>();
        for (CargoPackage p : pks) {
            List<PackageLeg> l = legs.findByPackageIdOrderBySeqAsc(p.getId());
            if (l.size() > longest.size()) {
                longest = l;
            }
            for (PackageLeg leg : l) {
                if (leg.getToStationId() != null && leg.getPlannedArrival() != null) {
                    arrival.merge(leg.getToStationId(), leg.getPlannedArrival(), (a, c) -> a.isBefore(c) ? a : c);
                }
            }
        }
        LinkedHashMap<UUID, Instant> order = new LinkedHashMap<>();
        for (PackageLeg leg : longest) {
            if (leg.getFromStationId() != null) {
                order.putIfAbsent(leg.getFromStationId(), arrival.get(leg.getFromStationId()));
            }
            if (leg.getToStationId() != null) {
                order.putIfAbsent(leg.getToStationId(), arrival.get(leg.getToStationId()));
            }
        }
        List<TrackTimeline.Planned> out = new ArrayList<>();
        order.forEach((id, at) -> out.add(new TrackTimeline.Planned(id, at)));
        return out;
    }

    private List<Item> items(List<BookingLine> ls, List<CargoPackage> pks, Level level) {
        Map<UUID, CargoPackage> byPkg = pks.stream().collect(Collectors.toMap(CargoPackage::getId, p -> p, (a, c) -> a));
        Map<UUID, Bundle> byBdl = byId(bundles::findAllById, ls.stream().map(BookingLine::getBundleId).toList(), Bundle::getId);
        return ls.stream().map(l -> {
            String status = l.getPackageId() != null && byPkg.get(l.getPackageId()) != null ? byPkg.get(l.getPackageId()).getStatus().name()
                    : l.getBundleId() != null && byBdl.get(l.getBundleId()) != null ? byBdl.get(l.getBundleId()).getStatus().name() : null;
            return new Item(l.getLineType(), l.getCode(), level == Level.PUBLIC ? null : l.getDescription(), l.getPackageCount(), l.getWeightKg(),
                    l.getVolumeCbm(), status);
        }).toList();
    }

    private List<Party> parties(Booking b, TrackTimeline t, Level level) {
        List<Party> out = new ArrayList<>();
        if (level != Level.PUBLIC) {
            out.add(new Party("Customer", b.getCustomerName(), null, null));
        }
        if (level == Level.INTERNAL && b.getSupplierName() != null) {
            out.add(new Party("Supplier", b.getSupplierName(), b.getSupplierPhone(), b.getSupplierAddress()));
        }
        if (b.getReceiverName() != null) {
            out.add(level == Level.PUBLIC ? new Party("Receiver", t.person(b.getReceiverName()), null, null)
                    : new Party("Receiver", b.getReceiverName(), b.getReceiverPhone(), b.getReceiverAddress()));
        }
        return out;
    }

    private static Money money(Booking b) {
        BigDecimal invoiced = b.getInvoicedAmount() == null ? BigDecimal.ZERO : b.getInvoicedAmount();
        BigDecimal paid = b.getPaidAmount() == null ? BigDecimal.ZERO : b.getPaidAmount();
        return new Money(b.getCurrency(), b.getTotalCost(), invoiced, paid, invoiced.subtract(paid).max(BigDecimal.ZERO),
                b.getInvoiceStatus() == null ? null : b.getInvoiceStatus().name(), b.getPaymentStatus() == null ? null : b.getPaymentStatus().name(),
                b.getInvoiceIds());
    }

    private static String name(Station s) {
        return s == null ? null : s.getName();
    }

    private static <T> Map<UUID, T> byId(java.util.function.Function<List<UUID>, List<T>> load, Collection<UUID> ids,
            java.util.function.Function<T, UUID> id) {
        List<UUID> wanted = ids.stream().filter(Objects::nonNull).distinct().sorted(Comparator.naturalOrder()).toList();
        Map<UUID, T> out = new HashMap<>();
        if (!wanted.isEmpty()) {
            load.apply(wanted).forEach(x -> out.put(id.apply(x), x));
        }
        return out;
    }
}
