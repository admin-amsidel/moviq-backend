/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.Option;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.PartnerDtos.PartnerDto;
import com.moviq.backend.dto.PartnerDtos.PartnerRequest;
import com.moviq.backend.entity.PartnerType;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.PartnerService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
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

/** Customers, agents, carriers and vendors. */
@Tag(name = "Customers")
@RestController
@RequestMapping("/api/partners")
@RequiredArgsConstructor
public class PartnerController {

    private final PartnerService service;

    @GetMapping
    @Checkpoint({Menus.PARTNERS})
    public PageResponse<PartnerDto> list(@RequestParam(required = false) PartnerType type, @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String sort) {
        return service.list(type, q, active, PageRequests.of(page, size, sort, "+name"));
    }

    /** Pick lists for forms (users, packages, bookings). */
    @GetMapping("/options")
    @Checkpoint({Menus.PARTNERS, Menus.USERS, Menus.PRICING, Menus.WAREHOUSES})
    public List<Option> options(@RequestParam PartnerType type) {
        return service.options(type);
    }

    @GetMapping("/{id}")
    @Checkpoint({Menus.PARTNERS})
    public PartnerDto get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @Checkpoint({Menus.PARTNER_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public PartnerDto create(@Valid @RequestBody PartnerRequest body) {
        return service.save(null, body);
    }

    @PutMapping("/{id}")
    @Checkpoint({Menus.PARTNER_EDIT})
    public PartnerDto update(@PathVariable UUID id, @Valid @RequestBody PartnerRequest body) {
        return service.save(id, body);
    }
}
