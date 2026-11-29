/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.security.TenantContext;
import jakarta.persistence.EntityManager;
import java.time.Year;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Human-readable, per-company document numbers such as {@code SHP-2026-000042}.
 * One atomic upsert per number, so parallel requests never get the same value.
 */
@Service
@RequiredArgsConstructor
public class NumberSequenceService {

    private final EntityManager entityManager;

    /** The next number of a brand's documents: SHP-NX-2026-000001; each brand counts on its own. */
    @Transactional(propagation = Propagation.MANDATORY)
    public String next(String prefix, String brandCode) {
        return next(prefix + "-" + brandCode);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String next(String prefix) {
        int year = Year.now().getValue();
        Number value = (Number) entityManager.createNativeQuery("""
                insert into {h-schema}number_sequence (company_id, seq_key, period, next_value)
                values (:company, :key, :period, 1)
                on conflict (company_id, seq_key, period)
                do update set next_value = number_sequence.next_value + 1
                returning next_value
                """)
                .setParameter("company", TenantContext.require())
                .setParameter("key", prefix)
                .setParameter("period", year)
                .getSingleResult();
        return format(prefix, year, value.longValue());
    }

    public static String format(String prefix, int year, long value) {
        return "%s-%d-%06d".formatted(prefix, year, value);
    }
}
