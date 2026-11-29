/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.ShipmentDtos.Proof;
import com.moviq.backend.dto.TrackDtos.Fact;
import com.moviq.backend.dto.TrackDtos.Level;
import com.moviq.backend.dto.TrackDtos.RouteStop;
import com.moviq.backend.dto.TrackDtos.Scan;
import com.moviq.backend.dto.TrackDtos.Step;
import com.moviq.backend.dto.TrackDtos.StepState;
import com.moviq.backend.entity.Booking;
import com.moviq.backend.entity.BookingLine;
import com.moviq.backend.entity.BookingStatus;
import com.moviq.backend.entity.Crew;
import com.moviq.backend.entity.Fleet;
import com.moviq.backend.entity.Shipment;
import com.moviq.backend.entity.ShipmentEvent;
import com.moviq.backend.entity.ShipmentStatus;
import com.moviq.backend.entity.Station;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Builds a booking's journey: the booking, its packages and bundles, then every station update in the order it happened,
 * then the steps still to come (planned transit stations, the destination, out for delivery, delivered). Works on
 * loaded rows only (no database), so it is tested on its own. What each step shows depends on the viewer's level: staff
 * see crew and who recorded each update; customers and the public see neither, and the public sees names masked.
 */
final class TrackTimeline {

    /** A station on the planned route (from the packages' route legs) and when the shipment should get there. */
    record Planned(UUID stationId, Instant plannedArrival) {
    }

    private static final Set<ShipmentStatus> TROUBLE = EnumSet.of(ShipmentStatus.DELIVERY_FAILED, ShipmentStatus.ON_HOLD,
            ShipmentStatus.RETURNED, ShipmentStatus.CANCELLED);

    private final Level level;
    private final Booking b;
    private final Shipment s;
    private final List<ShipmentEvent> events;
    private final Map<UUID, Station> stations;
    private final Map<UUID, Fleet> fleet;
    private final Map<UUID, Crew> crew;
    private final Map<UUID, List<Scan>> scans;
    private final Map<UUID, List<Proof>> proofs;
    private final List<BookingLine> lines;
    private final List<Planned> plan;
    private final Instant now;

    TrackTimeline(Level level, Booking b, Shipment s, List<ShipmentEvent> events, Map<UUID, Station> stations, Map<UUID, Fleet> fleet,
            Map<UUID, Crew> crew, Map<UUID, List<Scan>> scans, Map<UUID, List<Proof>> proofs, List<BookingLine> lines, List<Planned> plan,
            Instant now) {
        this.level = level;
        this.b = b;
        this.s = s;
        this.events = events;
        this.stations = stations;
        this.fleet = fleet;
        this.crew = crew;
        this.scans = scans;
        this.proofs = proofs;
        this.lines = lines;
        this.plan = plan;
        this.now = now;
    }

    // ------------------------------------------------------------------ the journey at a glance

    boolean cancelled() {
        return b.getStatus() == BookingStatus.CANCELLED || (s != null && s.getStatus() == ShipmentStatus.CANCELLED);
    }

    boolean finished() {
        return cancelled() || (s != null && s.getStatus().finished());
    }

    private boolean started() {
        return events.stream().anyMatch(e -> e.getStatus().moving() && e.getStatus() != ShipmentStatus.CANCELLED);
    }

    private boolean reachedDestination() {
        return events.stream().anyMatch(e -> (e.getStatus().atStation() && e.getStationId() != null && e.getStationId().equals(b.getToStationId()))
                || e.getStatus() == ShipmentStatus.OUT_FOR_DELIVERY || e.getStatus() == ShipmentStatus.DELIVERED);
    }

    /** The first planned stop the shipment should have reached by now but has not. */
    private Planned overdueStop() {
        if (finished()) {
            return null;
        }
        Set<UUID> visited = visited();
        return plan.stream().filter(p -> p.plannedArrival() != null && p.plannedArrival().isBefore(now) && !visited.contains(p.stationId())
                && !p.stationId().equals(b.getFromStationId())).findFirst().orElse(null);
    }

    StepState indicator() {
        if (cancelled()) {
            return StepState.EXCEPTION;
        }
        if (s == null || !started()) {
            return late() ? StepState.DELAYED : StepState.PENDING;
        }
        if (s.getStatus() == ShipmentStatus.DELIVERED) {
            return StepState.COMPLETED;
        }
        if (TROUBLE.contains(s.getStatus())) {
            return StepState.EXCEPTION;
        }
        return late() || overdueStop() != null ? StepState.DELAYED : StepState.IN_PROGRESS;
    }

    String indicatorNote() {
        if (cancelled()) {
            return "The booking was cancelled";
        }
        if (s != null && s.getStatus() == ShipmentStatus.DELIVERED) {
            Instant exp = b.getExpectedDeliveryAt();
            Instant at = s.getDeliveredAt();
            if (exp != null && at != null && at.isAfter(exp)) {
                return "Delivered " + span(Duration.between(exp, at)) + " late";
            }
            return exp != null ? "Delivered on time" : "Delivered";
        }
        if (s != null && s.getStatus() == ShipmentStatus.RETURNED) {
            return "Returned to the sender";
        }
        if (s != null && s.getStatus() == ShipmentStatus.DELIVERY_FAILED) {
            return "The delivery attempt failed";
        }
        if (s != null && s.getStatus() == ShipmentStatus.ON_HOLD) {
            return "The shipment is on hold";
        }
        if (late()) {
            return "Past the expected delivery by " + span(Duration.between(b.getExpectedDeliveryAt(), now));
        }
        Planned over = overdueStop();
        if (over != null && started()) {
            return "Behind schedule: expected at " + stationName(over.stationId()) + " " + span(Duration.between(over.plannedArrival(), now)) + " ago";
        }
        if (s == null) {
            return b.getStatus() == BookingStatus.BOOKED ? "Booked; waiting for the shipment to be confirmed" : "Waiting for the shipment";
        }
        if (!started()) {
            return "Shipment confirmed; waiting to start";
        }
        return "On the way";
    }

    private boolean late() {
        return !finished() && b.getExpectedDeliveryAt() != null && b.getExpectedDeliveryAt().isBefore(now);
    }

    // ------------------------------------------------------------------ steps

    List<Step> steps() {
        List<Step> out = new ArrayList<>();
        out.add(bookingStep());
        out.add(registeredStep());
        boolean startedYet = false;
        for (int i = 0; i < events.size(); i++) {
            ShipmentEvent e = events.get(i);
            boolean first = !startedYet && e.getStatus().moving() && e.getStatus() != ShipmentStatus.CANCELLED;
            startedYet |= first;
            out.add(eventStep(e, i, i == events.size() - 1, first));
        }
        if (b.getStatus() == BookingStatus.CANCELLED && events.stream().noneMatch(e -> e.getStatus() == ShipmentStatus.CANCELLED)) {
            out.add(new Step("CANCELLED", "Booking cancelled", StepState.EXCEPTION, b.getUpdatedAt(), null, null, null, null, null,
                    b.getRemarks(), List.of(), List.of(), List.of(), null, null));
        }
        if (!finished()) {
            out.addAll(pendingSteps());
        }
        return out;
    }

    private Step bookingStep() {
        List<Fact> f = new ArrayList<>();
        f.add(fact("Booking ID", b.getBookingNumber()));
        f.add(fact("Tracking ID", b.getTrackId()));
        if (b.getBookingDate() != null) {
            f.add(fact("Booking date", b.getBookingDate().toString()));
        }
        if (level != Level.PUBLIC) {
            f.add(fact("Customer", b.getCustomerName()));
        }
        f.add(fact("Receiver", person(b.getReceiverName())));
        if (level != Level.PUBLIC) {
            f.add(fact("Receiver phone", b.getReceiverPhone()));
            f.add(fact("Delivery address", b.getReceiverAddress()));
        }
        if (level == Level.INTERNAL) {
            f.add(fact("Supplier", b.getSupplierName()));
        }
        f.add(fact("Route", stationName(b.getFromStationId()) + " → " + stationName(b.getToStationId())));
        f.add(time("Expected delivery", b.getExpectedDeliveryAt()));
        return new Step("BOOKED", "Booking created", StepState.COMPLETED, b.getCreatedAt(), null, null, null, null,
                b.getBookingNumber(), null, clean(f), List.of(), List.of(), null, level == Level.INTERNAL ? b.getCreatedBy() : null);
    }

    private Step registeredStep() {
        List<String> pk = lines.stream().filter(l -> BookingLine.PACKAGE.equals(l.getLineType())).map(BookingLine::getCode).toList();
        List<String> bd = lines.stream().filter(l -> BookingLine.BUNDLE.equals(l.getLineType())).map(BookingLine::getCode).toList();
        Instant at = lines.stream().map(BookingLine::getCreatedAt).filter(Objects::nonNull).max(Instant::compareTo).orElse(b.getCreatedAt());
        List<Fact> f = new ArrayList<>();
        f.add(fact("Package IDs", pk.isEmpty() ? null : String.join(", ", pk)));
        f.add(fact("Bundle IDs", bd.isEmpty() ? null : String.join(", ", bd)));
        f.add(fact("Total packages", String.valueOf(b.getPackageCount())));
        f.add(fact("Total weight", amount(b.getTotalWeightKg(), "kg")));
        f.add(fact("Total volume", amount(b.getTotalVolumeCbm(), "m³")));
        String title = bd.isEmpty() ? (pk.size() == 1 ? "Package registered" : "Packages registered")
                : pk.isEmpty() ? (bd.size() == 1 ? "Bundle registered" : "Bundles registered") : "Packages & bundles registered";
        String note = b.getPackageCount() + (b.getPackageCount() == 1 ? " package" : " packages")
                + (bd.isEmpty() ? "" : " in " + bd.size() + (bd.size() == 1 ? " bundle" : " bundles"));
        return new Step("REGISTERED", title, StepState.COMPLETED, at, null, null, null, null, note, null, clean(f), List.of(), List.of(), null, null);
    }

    private Step eventStep(ShipmentEvent e, int index, boolean last, boolean firstMove) {
        Station st = stations.get(e.getStationId());
        ShipmentStatus x = e.getStatus();
        boolean atDestination = st != null && st.getId().equals(b.getToStationId());
        boolean atOrigin = st != null && st.getId().equals(b.getFromStationId());
        String title = firstMove ? "Shipment started" : switch (x) {
            case CREATED -> "Shipment confirmed";
            case READY_FOR_DISPATCH -> "Ready for dispatch";
            case PICKED_UP -> "Picked up";
            case ARRIVED_AT_STATION -> atDestination ? "Reached destination station" : "Arrived at transit station";
            case PROCESSING_AT_STATION -> atDestination ? "Processing at destination" : "Processing at station";
            case DEPARTED_FROM_STATION -> atOrigin ? "Departed from origin" : "Departed from transit station";
            case IN_TRANSIT -> "In transit";
            case OUT_FOR_DELIVERY -> "Out for delivery";
            case DELIVERED -> "Shipment delivered";
            case DELIVERY_FAILED -> "Delivery attempt failed";
            case ON_HOLD -> "Shipment on hold";
            case RETURNED -> "Returned to sender";
            case CANCELLED -> "Shipment cancelled";
        };
        String note = firstMove ? word(x) + (st == null ? "" : " · " + st.getName()) : st == null ? null : st.getName();

        Fleet fl = fleet.get(e.getFleetId());
        Crew cr = crew.get(e.getCrewId());
        List<Fact> f = new ArrayList<>();
        if (x == ShipmentStatus.CREATED || firstMove) {
            f.add(fact("Shipment ID", s == null ? null : s.getShipmentNumber()));
            f.add(fact("Starting station", stationName(st != null && firstMove ? st.getId() : b.getFromStationId())));
            if (firstMove) {
                f.add(time("Started", s != null && s.getStartAt() != null ? s.getStartAt() : e.getOccurredAt()));
            }
        }
        if (st != null && !(x == ShipmentStatus.CREATED || firstMove)) {
            f.add(fact(atDestination ? "Destination station" : "Station", st.getName() + " (" + st.getCode() + ")"));
        }
        f.add(time("Arrival", e.getArrivalAt()));
        f.add(time("Departure", e.getDepartureAt()));
        if (x == ShipmentStatus.OUT_FOR_DELIVERY) {
            f.add(fact("Delivery assignment", fleetLabel(fl) + (level == Level.INTERNAL && cr != null ? " · " + cr.getFullName() : "")));
            f.add(time("Out for delivery at", e.getOccurredAt()));
        } else {
            f.add(fact("Fleet", fl == null ? null : fleetLabel(fl)));
            if (level == Level.INTERNAL) {
                f.add(fact("Crew", cr == null ? null : cr.getFullName() + (cr.getPhone() == null ? "" : " · " + cr.getPhone())));
            }
        }
        f.add(fact("Shipment status", word(x)));
        if (x == ShipmentStatus.ARRIVED_AT_STATION && atDestination) {
            long here = scans.values().stream().flatMap(List::stream).filter(sc -> stationScan(sc, st)).map(Scan::itemCode).distinct().count();
            f.add(fact("Final package verification", here == 0 ? "Not scanned at the destination yet"
                    : here + " of " + lines.size() + " scanned here" + (here >= lines.size() ? " · all present" : "")));
        }
        List<Proof> pr = proofs.getOrDefault(e.getId(), List.of());
        if (x == ShipmentStatus.DELIVERED) {
            f.add(time("Delivered at", e.getOccurredAt()));
            f.add(fact("Received by", e.getReceivedBy() == null ? null : person(e.getReceivedBy())));
            f.add(fact("Delivery confirmation", level == Level.INTERNAL ? "Confirmed by " + e.getCreatedBy() : "Confirmed"));
            f.add(fact("Proof of delivery", pr.isEmpty() ? "Not attached" : pr.size() + (pr.size() == 1 ? " file" : " files") + " on record"));
        }
        List<Scan> sc = scans.getOrDefault(e.getId(), List.of());
        if (!sc.isEmpty()) {
            f.add(fact("Scanned", sc.size() + (sc.size() == 1 ? " barcode" : " barcodes")));
        }
        f.add(fact("Recorded", ShipmentEvent.SCAN.equals(e.getSource()) ? "Barcode scan" : ShipmentEvent.SYSTEM.equals(e.getSource()) ? "Automatic" : "Typed in"));

        StepState state = TROUBLE.contains(x) ? StepState.EXCEPTION
                : !last || finished() ? StepState.COMPLETED
                : indicator() == StepState.DELAYED ? StepState.DELAYED : StepState.IN_PROGRESS;
        boolean showPeople = level == Level.INTERNAL;
        List<Scan> visibleScans = level == Level.PUBLIC ? sc.stream().map(z -> new Scan(z.itemType(), z.itemCode(), null, z.scannedAt(), null)).toList()
                : showPeople ? sc : sc.stream().map(z -> new Scan(z.itemType(), z.itemCode(), z.description(), z.scannedAt(), null)).toList();
        return new Step(x.name() + "-" + index, title, state, e.getOccurredAt(), null, st == null ? null : st.getName(),
                st == null ? null : st.getCode(), x.name(), note, e.getRemarks(), clean(f), visibleScans,
                level == Level.PUBLIC ? List.of() : pr, e.getSource(), showPeople ? e.getCreatedBy() : null);
    }

    private boolean stationScan(Scan sc, Station st) {
        // scans are keyed by the update they came with; an update at the destination counts
        return events.stream().anyMatch(e -> st.getId().equals(e.getStationId()) && scans.getOrDefault(e.getId(), List.of()).contains(sc));
    }

    /** What is still to come: start, planned transit stations not passed yet, the destination, out for delivery, delivered. */
    private List<Step> pendingSteps() {
        List<Step> out = new ArrayList<>();
        if (s == null) {
            out.add(pending("P-CONFIRM", "Shipment confirmation", null, null, "The booking is confirmed for shipment"));
        }
        if (!started()) {
            out.add(pending("P-START", "Shipment start", b.getStartAt(), b.getFromStationId(), null));
        }
        Set<UUID> visited = visited();
        int lastVisited = -1;
        for (int i = 0; i < plan.size(); i++) {
            if (visited.contains(plan.get(i).stationId())) {
                lastVisited = i;
            }
        }
        for (int i = lastVisited + 1; i < plan.size(); i++) {
            Planned p = plan.get(i);
            if (p.stationId().equals(b.getFromStationId()) || p.stationId().equals(b.getToStationId()) || visited.contains(p.stationId())) {
                continue;
            }
            out.add(pending("P-STOP-" + i, "Arrive at transit station", p.plannedArrival(), p.stationId(), null));
        }
        if (!reachedDestination()) {
            Instant at = plan.stream().filter(p -> p.stationId().equals(b.getToStationId())).map(Planned::plannedArrival).filter(Objects::nonNull)
                    .findFirst().orElse(null);
            out.add(pending("P-DEST", "Reach destination station", at, b.getToStationId(), null));
        }
        if (s == null || s.getStatus() != ShipmentStatus.OUT_FOR_DELIVERY) {
            out.add(pending("P-OUT", "Out for delivery", null, null, null));
        }
        out.add(pending("P-DELIVERED", "Delivery", b.getExpectedDeliveryAt(), null, b.getExpectedDeliveryAt() == null ? null : "Expected delivery"));
        return out;
    }

    private Step pending(String key, String title, Instant plannedAt, UUID stationId, String note) {
        Station st = stations.get(stationId);
        StepState state = plannedAt != null && plannedAt.isBefore(now) ? StepState.DELAYED : StepState.PENDING;
        List<Fact> f = new ArrayList<>();
        if (st != null) {
            f.add(fact("Station", st.getName() + " (" + st.getCode() + ")"));
        }
        f.add(time("Planned", plannedAt));
        return new Step(key, title, state, null, plannedAt, st == null ? null : st.getName(), st == null ? null : st.getCode(), null,
                note != null ? note : st == null ? null : st.getName(), null, clean(f), List.of(), List.of(), null, null);
    }

    // ------------------------------------------------------------------ route

    private Set<UUID> visited() {
        Set<UUID> v = new LinkedHashSet<>();
        for (ShipmentEvent e : events) {
            if (e.getStationId() != null && (e.getStatus().atStation() || e.getStatus().moving() || e.getStatus() == ShipmentStatus.CREATED)) {
                v.add(e.getStationId());
            }
        }
        return v;
    }

    /** Origin, the stations passed (in the order reached), the planned ones still ahead, the destination. */
    List<RouteStop> route() {
        LinkedHashSet<UUID> order = new LinkedHashSet<>();
        if (b.getFromStationId() != null) {
            order.add(b.getFromStationId());
        }
        Set<UUID> visited = visited();
        visited.stream().filter(id -> !id.equals(b.getToStationId())).forEach(order::add);
        plan.stream().map(Planned::stationId).filter(id -> !id.equals(b.getToStationId())).forEach(order::add);
        if (b.getToStationId() != null) {
            order.add(b.getToStationId());
        }
        boolean delivered = s != null && s.getStatus() == ShipmentStatus.DELIVERED;
        UUID current = s == null ? null : s.getCurrentStationId();
        List<RouteStop> out = new ArrayList<>();
        for (UUID id : order) {
            Station st = stations.get(id);
            if (st == null) {
                continue;
            }
            Instant arrived = events.stream().filter(e -> id.equals(e.getStationId()) && e.getArrivalAt() != null).map(ShipmentEvent::getArrivalAt)
                    .min(Instant::compareTo).orElse(null);
            Instant departed = events.stream().filter(e -> id.equals(e.getStationId()) && e.getDepartureAt() != null)
                    .map(ShipmentEvent::getDepartureAt).max(Instant::compareTo).orElse(null);
            Instant planned = plan.stream().filter(p -> p.stationId().equals(id)).map(Planned::plannedArrival).filter(Objects::nonNull)
                    .findFirst().orElse(null);
            String role = id.equals(b.getFromStationId()) ? "ORIGIN" : id.equals(b.getToStationId()) ? "DESTINATION" : "TRANSIT";
            String state = delivered ? "VISITED" : id.equals(current) && !cancelled() ? "CURRENT"
                    : visited.contains(id) || departed != null ? "VISITED" : "PENDING";
            out.add(new RouteStop(st.getCode(), st.getName(), st.getCity(), st.getLatitude(), st.getLongitude(), role, state, planned, arrived,
                    departed));
        }
        return out;
    }

    // ------------------------------------------------------------------ helpers

    private String stationName(UUID id) {
        Station st = stations.get(id);
        return st == null ? "—" : st.getName();
    }

    private String fleetLabel(Fleet f) {
        if (f == null) {
            return "—";
        }
        String label = f.getName() != null ? f.getName() : f.getRegistrationNo();
        return label == null ? f.getCode() : f.getCode() + " · " + label;
    }

    /** The public page sees names masked (R*** S***); signed-in viewers see them whole. */
    String person(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        return level == Level.PUBLIC ? mask(name) : name;
    }

    static String mask(String name) {
        StringBuilder sb = new StringBuilder();
        for (String part : name.trim().split("\\s+")) {
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(part.charAt(0)).append("***");
        }
        return sb.toString();
    }

    static String span(Duration d) {
        long minutes = Math.max(0, d.toMinutes());
        if (minutes < 60) {
            return minutes + " min";
        }
        long hours = minutes / 60;
        if (hours < 48) {
            return hours + (hours == 1 ? " hour" : " hours");
        }
        long days = hours / 24;
        return days + " days";
    }

    private static String amount(BigDecimal v, String unit) {
        return v == null || v.signum() == 0 ? null : v.stripTrailingZeros().toPlainString() + " " + unit;
    }

    private static Fact fact(String label, String value) {
        return new Fact(label, value, null);
    }

    private static Fact time(String label, Instant at) {
        return new Fact(label, null, at);
    }

    private static List<Fact> clean(List<Fact> f) {
        return f.stream().filter(x -> (x.value() != null && !x.value().isBlank()) || x.at() != null).toList();
    }

    static String word(ShipmentStatus x) {
        String w = x.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(w.charAt(0)) + w.substring(1);
    }
}
