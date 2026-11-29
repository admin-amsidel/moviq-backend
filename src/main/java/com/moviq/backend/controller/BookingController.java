/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.BookingDtos.BookingDetail;
import com.moviq.backend.dto.BookingDtos.BookingRequest;
import com.moviq.backend.dto.BookingDtos.BookingRow;
import com.moviq.backend.dto.BookingDtos.Line;
import com.moviq.backend.dto.BookingDtos.Preview;
import com.moviq.backend.dto.BookingDtos.PreviewRequest;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.entity.BookingStatus;
import com.moviq.backend.entity.InvoiceStatus;
import com.moviq.backend.entity.PaymentStatus;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.BookingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Bookings")
@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService service;

    @GetMapping
    @Checkpoint({Menus.BOOKINGS})
    public PageResponse<BookingRow> list(@RequestParam(required = false) String q, @RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) InvoiceStatus invoiceStatus, @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(required = false) UUID customerId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String sort) {
        return service.list(q, status, invoiceStatus, paymentStatus, customerId, PageRequests.of(page, size, sort, "-createdAt"));
    }

    @GetMapping("/{id}")
    @Checkpoint({Menus.BOOKINGS})
    public BookingDetail get(@PathVariable UUID id) {
        return service.get(id);
    }

    /** A booking by its tracking ID (or booking number). */
    @GetMapping("/by-code")
    @Checkpoint({Menus.BOOKINGS})
    public BookingDetail byCode(@RequestParam String code) {
        return service.byCode(code);
    }

    /** The customer's packages and closed bundles that can go on a booking. */
    @GetMapping("/candidates")
    @Checkpoint({Menus.BOOKING_EDIT})
    public List<Line> candidates(@RequestParam UUID customerId, @RequestParam(required = false) UUID bookingId) {
        return service.candidates(customerId, bookingId);
    }

    /** The lines, totals, cost and details a selection would make. */
    @PostMapping("/preview")
    @Checkpoint({Menus.BOOKING_EDIT})
    public Preview preview(@Valid @RequestBody PreviewRequest body) {
        return service.preview(body);
    }

    @PostMapping
    @Checkpoint({Menus.BOOKING_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public BookingDetail create(@Valid @RequestBody BookingRequest body) {
        return service.create(body);
    }

    @PutMapping("/{id}")
    @Checkpoint({Menus.BOOKING_EDIT})
    public BookingDetail update(@PathVariable UUID id, @Valid @RequestBody BookingRequest body) {
        return service.update(id, body);
    }

    @PostMapping("/{id}/confirm")
    @Checkpoint({Menus.BOOKING_CONFIRM})
    public BookingDetail confirm(@PathVariable UUID id) {
        return service.confirm(id);
    }

    @PostMapping("/{id}/cancel")
    @Checkpoint({Menus.BOOKING_CONFIRM})
    public BookingDetail cancel(@PathVariable UUID id, @RequestBody(required = false) Map<String, String> body) {
        return service.cancel(id, body == null ? null : body.get("reason"));
    }
}
