/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** What each shipment status means for further updates, stations and the booking. */
class ShipmentStatusTest {

    @Test
    void deliveredReturnedAndCancelledEndTheJourney() {
        assertThat(ShipmentStatus.DELIVERED.finished()).isTrue();
        assertThat(ShipmentStatus.RETURNED.finished()).isTrue();
        assertThat(ShipmentStatus.CANCELLED.finished()).isTrue();
        assertThat(ShipmentStatus.DELIVERY_FAILED.finished()).isFalse();
        assertThat(ShipmentStatus.ON_HOLD.finished()).isFalse();
    }

    @Test
    void stationStatusesNeedAStation() {
        assertThat(ShipmentStatus.ARRIVED_AT_STATION.atStation()).isTrue();
        assertThat(ShipmentStatus.PROCESSING_AT_STATION.atStation()).isTrue();
        assertThat(ShipmentStatus.DEPARTED_FROM_STATION.atStation()).isTrue();
        assertThat(ShipmentStatus.IN_TRANSIT.atStation()).isFalse();
    }

    @Test
    void theBookingIsInTransitOnceTheShipmentMoves() {
        assertThat(ShipmentStatus.CREATED.moving()).isFalse();
        assertThat(ShipmentStatus.READY_FOR_DISPATCH.moving()).isFalse();
        assertThat(ShipmentStatus.PICKED_UP.moving()).isTrue();
        assertThat(ShipmentStatus.ON_HOLD.moving()).isTrue();
    }
}
