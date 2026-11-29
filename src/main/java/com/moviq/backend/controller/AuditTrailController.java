/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.AuditTrailService;
import com.moviq.backend.service.AuditTrailService.AuditTrailRow;
import com.moviq.backend.service.AuditTrailService.Filters;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Administration > Audit trail (checkpoint 9005): read only; the database writes it. */
@RestController
@RequestMapping("/api/audit-trail")
@RequiredArgsConstructor
@Checkpoint({Menus.AUDIT})
public class AuditTrailController {

    private final AuditTrailService service;

    @GetMapping
    public PageResponse<AuditTrailRow> list(@RequestParam(required = false) String q,
            @RequestParam(required = false) String table, @RequestParam(required = false) String operation,
            @RequestParam(required = false) String username, @RequestParam(required = false) String recordId,
            @RequestParam(required = false) Long txId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size,
            @RequestParam(required = false) String sort) {
        return service.list(q, table, operation, username, recordId, txId, from, to,
                PageRequests.of(page, size, sort, "-occurredAt"));
    }

    @GetMapping("/filters")
    public Filters filters() {
        return service.filters();
    }
}
