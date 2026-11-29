/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.entity.AuditLog;
import com.moviq.backend.repository.AuditLogRepository;
import com.moviq.backend.security.TenantContext;
import com.moviq.backend.util.Specs;
import com.moviq.backend.dto.PageResponse;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository repository;

    public record AuditLogDto(UUID id, String action, String entityType, UUID entityId, String details,
            String username, Instant occurredAt) {

        static AuditLogDto from(AuditLog a) {
            return new AuditLogDto(a.getId(), a.getAction(), a.getEntityType(), a.getEntityId(), a.getDetails(),
                    a.getUsername(), a.getOccurredAt());
        }
    }

    /** Records an action of the signed-in user in their company, within the caller's transaction. */
    @Transactional
    public void record(String action, String entityType, UUID entityId, String details) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        record(TenantContext.current().orElse(null), auth == null ? "system" : auth.getName(), action, entityType,
                entityId, details);
    }

    @Transactional
    public void record(UUID companyId, String username, String action, String entityType, UUID entityId,
            String details) {
        AuditLog log = new AuditLog();
        log.setCompanyId(companyId);
        log.setUsername(username);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDetails(details == null ? null : details.length() > 1000 ? details.substring(0, 1000) : details);
        log.setOccurredAt(Instant.now());
        repository.save(log);
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogDto> list(String q, String entityType, Pageable pageable) {
        Specification<AuditLog> spec = Specs.<AuditLog>eq("companyId", TenantContext.require())
                .and(Specs.eq("entityType", entityType))
                .and(Specs.textSearch(q, "action", "username", "details"));
        return PageResponse.of(repository.findAll(spec, pageable), AuditLogDto::from);
    }
}
