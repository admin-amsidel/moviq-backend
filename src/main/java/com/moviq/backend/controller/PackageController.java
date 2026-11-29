/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.PackagingDtos.PackageDetail;
import com.moviq.backend.dto.PackagingDtos.PackageQuote;
import com.moviq.backend.dto.PackagingDtos.PackageQuoteRequest;
import com.moviq.backend.dto.PackagingDtos.PackageRequest;
import com.moviq.backend.dto.PackagingDtos.PackageRow;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.entity.PackageStatus;
import com.moviq.backend.entity.Priority;
import com.moviq.backend.entity.TransferMode;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.PackageService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

@Tag(name = "Packaging")
@RestController
@RequestMapping("/api/packages")
@RequiredArgsConstructor
public class PackageController {

    private final PackageService service;

    @GetMapping
    @Checkpoint({Menus.PACKAGES})
    public PageResponse<PackageRow> list(@RequestParam(required = false) String q, @RequestParam(required = false) PackageStatus status,
            @RequestParam(required = false) Priority priority, @RequestParam(required = false) TransferMode mode,
            @RequestParam(required = false) UUID customerId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String sort) {
        return service.list(q, status, priority, mode, customerId, PageRequests.of(page, size, sort, "-createdAt"));
    }

    @GetMapping("/{id}")
    @Checkpoint({Menus.PACKAGES, Menus.PACKAGE_SCAN})
    public PackageDetail get(@PathVariable UUID id) {
        return service.get(id);
    }

    /** A scanned QR code (its link) or barcode (the package code). */
    @GetMapping("/by-code")
    @Checkpoint({Menus.PACKAGES, Menus.PACKAGE_SCAN})
    public PackageDetail byCode(@RequestParam String code) {
        return service.byCode(code);
    }

    @PostMapping
    @Checkpoint({Menus.PACKAGE_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public PackageDetail create(@Valid @RequestBody PackageRequest body) {
        return service.save(null, body);
    }

    @PutMapping("/{id}")
    @Checkpoint({Menus.PACKAGE_EDIT})
    public PackageDetail update(@PathVariable UUID id, @Valid @RequestBody PackageRequest body) {
        return service.save(id, body);
    }

    @PostMapping("/{id}/cancel")
    @Checkpoint({Menus.PACKAGE_EDIT})
    public PackageDetail cancel(@PathVariable UUID id, @RequestBody(required = false) Map<String, String> body) {
        return service.cancel(id, body == null ? null : body.get("reason"));
    }

    /** Automatic pricing while filling in a package: the fitting rate cards, the best (cheapest) first. */
    @PostMapping("/quote")
    @Checkpoint({Menus.PACKAGE_EDIT})
    public PackageQuote quote(@Valid @RequestBody PackageQuoteRequest body) {
        return service.quote(body);
    }
}
