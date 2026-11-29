/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.TrackDtos.TrackView;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.ShipmentTrackingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Shipment tracking: the journey of a booking as a timeline, for staff, customers (their own) and the public page. */
@Tag(name = "Tracking")
@RestController
@RequiredArgsConstructor
public class ShipmentTrackController {

    private final ShipmentTrackingService service;

    /** Signed in: a tracking ID, booking, shipment, package or bundle number, or a QR code's link. */
    @GetMapping("/api/track")
    @Checkpoint({Menus.SHIPMENT_TRACK, Menus.SHIPMENTS})
    public ResponseEntity<TrackView> track(@RequestParam String code) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.track(code));
    }

    /** No sign-in: the tracking ID only; no money, supplier or staff details, names masked. */
    @GetMapping("/api/public/track/{trackId}")
    public ResponseEntity<TrackView> publicTrack(@PathVariable String trackId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.publicTrack(trackId));
    }
}
