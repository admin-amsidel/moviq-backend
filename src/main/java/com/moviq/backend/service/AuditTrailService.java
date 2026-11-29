/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.entity.AuditTrail;
import com.moviq.backend.repository.AuditTrailRepository;
import com.moviq.backend.security.TenantContext;
import com.moviq.backend.util.Specs;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/** Reads the audit trail of the signed-in person's company (the database writes it; see V9__audit_trail.sql). */
@Service
@RequiredArgsConstructor
public class AuditTrailService {

    /** Days in the filter are India days, as the company works. */
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    private final AuditTrailRepository repository;

    public record AuditTrailRow(Long id, Instant occurredAt, String tableName, String recordId, String operation,
            String username, UUID userId, String clientIp, String request, Long txId, List<String> changedColumns,
            String oldData, String newData) {

        static AuditTrailRow from(AuditTrail a) {
            return new AuditTrailRow(a.getId(), a.getOccurredAt(), a.getTableName(), a.getRecordId(), a.getOperation(),
                    a.getUsername(), a.getUserId(), a.getClientIp(), a.getRequest(), a.getTxId(),
                    a.getChangedColumns() == null || a.getChangedColumns().isBlank() ? List.of()
                            : List.of(a.getChangedColumns().split(",")),
                    a.getOldData(), a.getNewData());
        }
    }

    /** What the page's filters offer: the tables and the people found in this company's trail. */
    public record Filters(List<String> tables, List<String> users) {
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditTrailRow> list(String q, String table, String operation, String username, String recordId,
            Long txId, LocalDate from, LocalDate to, Pageable pageable) {
        Specification<AuditTrail> spec = Specs.<AuditTrail>eq("companyId", TenantContext.require())
                .and(Specs.eq("tableName", table))
                .and(Specs.eq("operation", operation))
                .and(Specs.eq("username", username))
                .and(Specs.eq("recordId", recordId))
                .and(Specs.eq("txId", txId))
                .and(Specs.textSearch(q, "recordId", "username", "changedColumns", "request", "tableName"))
                .and(between(from, to));
        return PageResponse.of(repository.findAll(spec, pageable), AuditTrailRow::from);
    }

    @Transactional(readOnly = true)
    public Filters filters() {
        UUID company = TenantContext.require();
        return new Filters(repository.tables(company), repository.users(company));
    }

    private static Specification<AuditTrail> between(LocalDate from, LocalDate to) {
        return (root, query, cb) -> {
            var p = cb.conjunction();
            if (from != null) {
                p = cb.and(p, cb.greaterThanOrEqualTo(root.<Instant>get("occurredAt"), from.atStartOfDay(ZONE).toInstant()));
            }
            if (to != null) {
                p = cb.and(p, cb.lessThan(root.<Instant>get("occurredAt"), to.plusDays(1).atStartOfDay(ZONE).toInstant()));
            }
            return p;
        };
    }
}
