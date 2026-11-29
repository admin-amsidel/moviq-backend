/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.PricingDtos.PricingRuleDto;
import com.moviq.backend.dto.PricingDtos.PricingRuleRequest;
import com.moviq.backend.dto.PricingDtos.Quote;
import com.moviq.backend.dto.PricingDtos.QuoteRequest;
import com.moviq.backend.entity.TransferMode;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.PricingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

/** Pricing rules and the best price for a package. */
@Tag(name = "Pricing")
@RestController
@RequestMapping("/api/pricing")
@RequiredArgsConstructor
public class PricingController {

    private final PricingService service;

    @GetMapping
    @Checkpoint({Menus.PRICING})
    public PageResponse<PricingRuleDto> list(@RequestParam(required = false) TransferMode transferMode, @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String sort) {
        return service.list(transferMode, q, active, PageRequests.of(page, size, sort, "+name"));
    }

    @GetMapping("/{id}")
    @Checkpoint({Menus.PRICING})
    public PricingRuleDto get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @Checkpoint({Menus.PRICING_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public PricingRuleDto create(@Valid @RequestBody PricingRuleRequest body) {
        return service.save(null, body);
    }

    @PutMapping("/{id}")
    @Checkpoint({Menus.PRICING_EDIT})
    public PricingRuleDto update(@PathVariable UUID id, @Valid @RequestBody PricingRuleRequest body) {
        return service.save(id, body);
    }

    /** The best (cheapest) price for a package, with every matching rule. */
    @PostMapping("/quote")
    @Checkpoint({Menus.PRICING})
    public Quote quote(@Valid @RequestBody QuoteRequest body) {
        return service.quote(body);
    }
}
