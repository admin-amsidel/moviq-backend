/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.ShipmentDtos.CreateShipment;
import com.moviq.backend.dto.ShipmentDtos.Resolved;
import com.moviq.backend.dto.ShipmentDtos.ShipmentChange;
import com.moviq.backend.dto.ShipmentDtos.ShipmentDetail;
import com.moviq.backend.dto.ShipmentDtos.ShipmentRow;
import com.moviq.backend.dto.ShipmentDtos.StationActivity;
import com.moviq.backend.dto.ShipmentDtos.UpdateRequest;
import com.moviq.backend.entity.ShipmentStatus;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.FinanceService;
import com.moviq.backend.service.ShipmentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Shipments")
@RestController
@RequestMapping("/api/shipments")
@RequiredArgsConstructor
public class ShipmentController {

    private final ShipmentService service;

    @GetMapping
    @Checkpoint({Menus.SHIPMENTS})
    public PageResponse<ShipmentRow> list(@RequestParam(required = false) String q, @RequestParam(required = false) ShipmentStatus status,
            @RequestParam(required = false) UUID stationId, @RequestParam(required = false) UUID fleetId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return service.list(q, status, stationId, fleetId, PageRequests.of(page, size, sort, "-lastUpdateAt"));
    }

    @GetMapping("/{id}")
    @Checkpoint({Menus.SHIPMENTS, Menus.SHIPMENT_UPDATE})
    public ShipmentDetail get(@PathVariable UUID id) {
        return service.get(id);
    }

    /** A scanned or typed code: tracking ID, shipment or booking number, package or bundle barcode, or a QR code's link. */
    @GetMapping("/resolve")
    @Checkpoint({Menus.SHIPMENTS, Menus.SHIPMENT_UPDATE})
    public Resolved resolve(@RequestParam String code) {
        return service.resolve(code);
    }

    /** A station's own activity record: every update made there, newest first. */
    @GetMapping("/station-log")
    @Checkpoint({Menus.SHIPMENTS, Menus.SHIPMENT_UPDATE})
    public List<StationActivity> stationLog(@RequestParam UUID stationId, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        return service.stationLog(stationId, from, to);
    }

    @PostMapping
    @Checkpoint({Menus.SHIPMENT_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public ShipmentDetail create(@Valid @RequestBody CreateShipment body) {
        return service.create(body);
    }

    @PutMapping("/{id}")
    @Checkpoint({Menus.SHIPMENT_EDIT})
    public ShipmentDetail change(@PathVariable UUID id, @Valid @RequestBody ShipmentChange body) {
        return service.change(id, body);
    }

    /** A station update: added to the shipment's history, never replacing an earlier one. */
    @PostMapping("/{id}/updates")
    @Checkpoint({Menus.SHIPMENT_UPDATE})
    @ResponseStatus(HttpStatus.CREATED)
    public ShipmentDetail addUpdate(@PathVariable UUID id, @Valid @RequestBody UpdateRequest body) {
        return service.addUpdate(id, body);
    }

    /** Proof of delivery (photo or signed note) for a delivered, delivery failed or returned update. */
    @PostMapping(path = "/{id}/updates/{eventId}/proofs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Checkpoint({Menus.SHIPMENT_UPDATE})
    public ShipmentDetail addProof(@PathVariable UUID id, @PathVariable UUID eventId, @RequestPart("file") MultipartFile file) {
        return service.addProof(id, eventId, file);
    }

    @GetMapping("/{id}/proofs/{proofId}")
    @Checkpoint({Menus.SHIPMENTS, Menus.SHIPMENT_UPDATE, Menus.SHIPMENT_TRACK})
    public ResponseEntity<byte[]> proof(@PathVariable UUID id, @PathVariable UUID proofId, @RequestParam(defaultValue = "false") boolean download) {
        FinanceService.Download d = service.proof(id, proofId);
        ContentDisposition cd = (download ? ContentDisposition.attachment() : ContentDisposition.inline()).filename(d.fileName()).build();
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store").contentType(MediaType.parseMediaType(d.contentType())).body(d.content());
    }
}
