/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The tracking timeline: steps in order, the current stage, what is still to come, delays, exceptions and who sees what. */
class TrackTimelineTest {

    private final Instant now = Instant.parse("2026-11-13T12:00:00Z");
    private Station mumbai;
    private Station pune;
    private Station delhi;
    private Fleet truck;
    private Crew driver;
    private Booking booking;
    private Shipment shipment;
    private final List<ShipmentEvent> events = new ArrayList<>();
    private final Map<UUID, List<Scan>> scans = new HashMap<>();
    private final Map<UUID, List<Proof>> proofs = new HashMap<>();
    private List<TrackTimeline.Planned> plan = List.of();

    @BeforeEach
    void journey() {
        mumbai = station("BOM", "Mumbai Hub");
        pune = station("PNQ", "Pune Transit");
        delhi = station("DEL", "Delhi Hub");
        truck = new Fleet();
        truck.setId(UUID.randomUUID());
        truck.setCode("TRK-01");
        truck.setName("Tata Ultra");
        driver = new Crew();
        driver.setId(UUID.randomUUID());
        driver.setFullName("Ramesh Kumar");
        driver.setPhone("+91 98200 00000");

        booking = new Booking();
        booking.setId(UUID.randomUUID());
        booking.setBookingNumber("BKG-MAIN-2026-000001");
        booking.setTrackId("TRK-MAIN-7K3M9Q2XP");
        booking.setCustomerName("Bluewave Retail");
        booking.setSupplierName("Highway Haulers");
        booking.setReceiverName("Sanjay Mehta");
        booking.setReceiverPhone("+91 99000 11111");
        booking.setFromStationId(mumbai.getId());
        booking.setToStationId(delhi.getId());
        booking.setPackageCount(3);
        booking.setTotalWeightKg(new BigDecimal("120.500"));
        booking.setStatus(BookingStatus.IN_TRANSIT);
        booking.setCreatedAt(now.minus(Duration.ofDays(3)));
        booking.setCreatedBy("manager");
        booking.setExpectedDeliveryAt(now.plus(Duration.ofDays(2)));

        shipment = new Shipment();
        shipment.setId(UUID.randomUUID());
        shipment.setShipmentNumber("SHP-MAIN-2026-000001");
        shipment.setStatus(ShipmentStatus.CREATED);
        shipment.setCreatedAt(now.minus(Duration.ofDays(2)));
        shipment.setCurrentStationId(mumbai.getId());
    }

    @Test
    void stepsFollowTheJourneyAndTheCurrentStageIsInProgress() {
        add(ShipmentStatus.CREATED, mumbai, null, null, Duration.ofDays(2));
        add(ShipmentStatus.DEPARTED_FROM_STATION, mumbai, null, now.minus(Duration.ofHours(30)), null);
        add(ShipmentStatus.ARRIVED_AT_STATION, pune, now.minus(Duration.ofHours(20)), null, null);

        TrackTimeline t = timeline(Level.INTERNAL);
        List<Step> steps = t.steps();
        assertThat(steps).extracting(Step::title).containsExactly("Booking created", "Packages registered", "Shipment confirmed",
                "Shipment started", "Arrived at transit station", "Reach destination station", "Out for delivery", "Delivery");
        assertThat(steps).extracting(Step::state).containsExactly(StepState.COMPLETED, StepState.COMPLETED, StepState.COMPLETED,
                StepState.COMPLETED, StepState.IN_PROGRESS, StepState.PENDING, StepState.PENDING, StepState.PENDING);
        assertThat(t.indicator()).isEqualTo(StepState.IN_PROGRESS);
        // staff see the crew and who recorded it
        Step started = steps.get(3);
        assertThat(started.facts()).extracting(Fact::label).contains("Shipment ID", "Starting station", "Started", "Fleet", "Crew");
        assertThat(started.updatedBy()).isEqualTo("hub-clerk");
        // route: origin passed, Pune now, Delhi ahead
        assertThat(t.route()).extracting(RouteStop::code, RouteStop::state)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("BOM", "VISITED"), org.assertj.core.groups.Tuple.tuple("PNQ", "CURRENT"),
                        org.assertj.core.groups.Tuple.tuple("DEL", "PENDING"));
    }

    @Test
    void plannedTransitStationsShowAsPendingAndAMissedOneIsDelayed() {
        Station jaipur = station("JAI", "Jaipur Transit");
        plan = List.of(new TrackTimeline.Planned(mumbai.getId(), null), new TrackTimeline.Planned(pune.getId(), now.minus(Duration.ofHours(1))),
                new TrackTimeline.Planned(jaipur.getId(), now.plus(Duration.ofHours(10))),
                new TrackTimeline.Planned(delhi.getId(), now.plus(Duration.ofDays(1))));
        add(ShipmentStatus.CREATED, mumbai, null, null, Duration.ofDays(2));
        add(ShipmentStatus.DEPARTED_FROM_STATION, mumbai, null, now.minus(Duration.ofHours(30)), null);

        TrackTimeline t = timeline(Level.CUSTOMER);
        List<Step> steps = t.steps();
        assertThat(steps).extracting(Step::title).containsSubsequence("Shipment started", "Arrive at transit station",
                "Arrive at transit station", "Reach destination station");
        Step puneStep = steps.stream().filter(s -> "PNQ".equals(s.stationCode())).findFirst().orElseThrow();
        Step jaipurStep = steps.stream().filter(s -> "JAI".equals(s.stationCode())).findFirst().orElseThrow();
        assertThat(puneStep.state()).isEqualTo(StepState.DELAYED);
        assertThat(jaipurStep.state()).isEqualTo(StepState.PENDING);
        assertThat(t.indicator()).isEqualTo(StepState.DELAYED);
        assertThat(t.indicatorNote()).startsWith("Behind schedule: expected at Pune Transit");
        assertThat(t.route()).extracting(RouteStop::code).containsExactly("BOM", "PNQ", "JAI", "DEL");
    }

    @Test
    void pastTheExpectedDeliveryIsDelayed() {
        booking.setExpectedDeliveryAt(now.minus(Duration.ofHours(5)));
        add(ShipmentStatus.CREATED, mumbai, null, null, Duration.ofDays(2));
        add(ShipmentStatus.IN_TRANSIT, null, null, null, Duration.ofHours(10));
        TrackTimeline t = timeline(Level.INTERNAL);
        assertThat(t.indicator()).isEqualTo(StepState.DELAYED);
        assertThat(t.indicatorNote()).isEqualTo("Past the expected delivery by 5 hours");
        List<Step> steps = t.steps();
        assertThat(steps.get(steps.size() - 1).state()).isEqualTo(StepState.DELAYED);
        assertThat(steps.stream().filter(s -> s.status() != null && s.status().equals("IN_TRANSIT")).findFirst().orElseThrow().state())
                .isEqualTo(StepState.DELAYED);
    }

    @Test
    void aFailedDeliveryIsAnException() {
        add(ShipmentStatus.CREATED, mumbai, null, null, Duration.ofDays(2));
        add(ShipmentStatus.OUT_FOR_DELIVERY, delhi, null, null, Duration.ofHours(6));
        add(ShipmentStatus.DELIVERY_FAILED, delhi, null, null, Duration.ofHours(2));
        TrackTimeline t = timeline(Level.INTERNAL);
        assertThat(t.indicator()).isEqualTo(StepState.EXCEPTION);
        Step failed = t.steps().stream().filter(s -> "DELIVERY_FAILED".equals(s.status())).findFirst().orElseThrow();
        assertThat(failed.state()).isEqualTo(StepState.EXCEPTION);
        assertThat(failed.title()).isEqualTo("Delivery attempt failed");
        // after a failed attempt, going out again is still to come
        assertThat(t.steps()).extracting(Step::key).contains("P-OUT", "P-DELIVERED");
    }

    @Test
    void aLateDeliveryIsCompletedWithItsProofAndNothingIsLeftPending() {
        booking.setExpectedDeliveryAt(now.minus(Duration.ofDays(1)));
        add(ShipmentStatus.CREATED, mumbai, null, null, Duration.ofDays(2));
        add(ShipmentStatus.ARRIVED_AT_STATION, delhi, now.minus(Duration.ofHours(8)), null, null);
        ShipmentEvent delivered = add(ShipmentStatus.DELIVERED, null, null, null, Duration.ofHours(1));
        delivered.setReceivedBy("Sanjay Mehta");
        shipment.setStatus(ShipmentStatus.DELIVERED);
        shipment.setDeliveredAt(delivered.getOccurredAt());
        proofs.put(delivered.getId(), List.of(new Proof(UUID.randomUUID(), "pod.jpg", "image/jpeg", 1200, now)));

        TrackTimeline staff = timeline(Level.INTERNAL);
        assertThat(staff.finished()).isTrue();
        assertThat(staff.indicator()).isEqualTo(StepState.COMPLETED);
        assertThat(staff.indicatorNote()).isEqualTo("Delivered 23 hours late");
        assertThat(staff.steps()).noneMatch(s -> s.state() == StepState.PENDING);
        Step last = staff.steps().get(staff.steps().size() - 1);
        assertThat(last.title()).isEqualTo("Shipment delivered");
        assertThat(last.state()).isEqualTo(StepState.COMPLETED);
        assertThat(last.proofs()).hasSize(1);
        assertThat(fact(last, "Received by")).isEqualTo("Sanjay Mehta");
        assertThat(fact(last, "Delivery confirmation")).isEqualTo("Confirmed by hub-clerk");
        assertThat(staff.route()).allMatch(r -> r.state().equals("VISITED"));

        // the public page: names masked, no proof files, no crew, no one's user name
        TrackTimeline pub = timeline(Level.PUBLIC);
        Step pubLast = pub.steps().get(pub.steps().size() - 1);
        assertThat(fact(pubLast, "Received by")).isEqualTo("S*** M***");
        assertThat(fact(pubLast, "Proof of delivery")).isEqualTo("1 file on record");
        assertThat(pubLast.proofs()).isEmpty();
        assertThat(pubLast.updatedBy()).isNull();
        assertThat(pub.steps()).flatExtracting(Step::facts).extracting(Fact::label).doesNotContain("Crew", "Supplier", "Customer", "Receiver phone");
        assertThat(pub.steps().get(0).updatedBy()).isNull();
    }

    @Test
    void aBookingWithoutShipmentWaitsForConfirmation() {
        booking.setStatus(BookingStatus.BOOKED);
        shipment = null;
        TrackTimeline t = new TrackTimeline(Level.CUSTOMER, booking, null, List.of(), stations(), Map.of(), Map.of(), Map.of(), Map.of(),
                lines(), plan, now);
        assertThat(t.indicator()).isEqualTo(StepState.PENDING);
        assertThat(t.steps()).extracting(Step::key).containsExactly("BOOKED", "REGISTERED", "P-CONFIRM", "P-START", "P-DEST", "P-OUT", "P-DELIVERED");
        // customers see their customer and receiver, never the supplier
        assertThat(t.steps().get(0).facts()).extracting(Fact::label).contains("Customer", "Receiver phone").doesNotContain("Supplier");
    }

    @Test
    void aCancelledBookingEnds() {
        booking.setStatus(BookingStatus.CANCELLED);
        add(ShipmentStatus.CREATED, mumbai, null, null, Duration.ofDays(2));
        add(ShipmentStatus.CANCELLED, null, null, null, Duration.ofDays(1));
        shipment.setStatus(ShipmentStatus.CANCELLED);
        TrackTimeline t = timeline(Level.INTERNAL);
        assertThat(t.indicator()).isEqualTo(StepState.EXCEPTION);
        assertThat(t.steps()).noneMatch(s -> s.state() == StepState.PENDING);
        assertThat(t.steps().get(t.steps().size() - 1).title()).isEqualTo("Shipment cancelled");
    }

    @Test
    void namesAreMaskedAndSpansRead() {
        assertThat(TrackTimeline.mask("Sanjay  Mehta")).isEqualTo("S*** M***");
        assertThat(TrackTimeline.span(Duration.ofMinutes(42))).isEqualTo("42 min");
        assertThat(TrackTimeline.span(Duration.ofHours(1))).isEqualTo("1 hour");
        assertThat(TrackTimeline.span(Duration.ofHours(50))).isEqualTo("2 days");
        assertThat(ShipmentTrackingService.normalise(" https://x.example/track/trk-main-7k3m9q2xp ")).isEqualTo("TRK-MAIN-7K3M9Q2XP");
    }

    // ------------------------------------------------------------------ helpers

    private TrackTimeline timeline(Level level) {
        if (!events.isEmpty() && shipment.getStatus() == ShipmentStatus.CREATED) {
            ShipmentEvent last = events.get(events.size() - 1);
            shipment.setStatus(last.getStatus());
            if (last.getStationId() != null) {
                shipment.setCurrentStationId(last.getStationId());
            }
        }
        return new TrackTimeline(level, booking, shipment, events, stations(), Map.of(truck.getId(), truck), Map.of(driver.getId(), driver),
                scans, proofs, lines(), plan, now);
    }

    private ShipmentEvent add(ShipmentStatus status, Station at, Instant arrival, Instant departure, Duration ago) {
        ShipmentEvent e = new ShipmentEvent();
        e.setId(UUID.randomUUID());
        e.setStatus(status);
        e.setStationId(at == null ? null : at.getId());
        e.setArrivalAt(arrival);
        e.setDepartureAt(departure);
        e.setFleetId(truck.getId());
        e.setCrewId(driver.getId());
        e.setOccurredAt(departure != null ? departure : arrival != null ? arrival : now.minus(ago));
        e.setCreatedAt(e.getOccurredAt());
        e.setCreatedBy("hub-clerk");
        e.setSource(ShipmentEvent.MANUAL);
        events.add(e);
        return e;
    }

    private Map<UUID, Station> stations() {
        Map<UUID, Station> m = new HashMap<>();
        for (Station s : List.of(mumbai, pune, delhi)) {
            m.put(s.getId(), s);
        }
        plan.forEach(p -> m.computeIfAbsent(p.stationId(), id -> station("JAI", "Jaipur Transit", id)));
        return m;
    }

    private List<BookingLine> lines() {
        List<BookingLine> out = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            BookingLine l = new BookingLine();
            l.setLineNo(i);
            l.setLineType(BookingLine.PACKAGE);
            l.setCode("PKG-MAIN-2026-00000" + i);
            l.setCreatedAt(booking.getCreatedAt());
            out.add(l);
        }
        return out;
    }

    private static String fact(Step s, String label) {
        return s.facts().stream().filter(f -> f.label().equals(label)).map(Fact::value).findFirst().orElse(null);
    }

    private static Station station(String code, String name) {
        return station(code, name, UUID.randomUUID());
    }

    private static Station station(String code, String name, UUID id) {
        Station s = new Station();
        s.setId(id);
        s.setCode(code);
        s.setName(name);
        return s;
    }
}
