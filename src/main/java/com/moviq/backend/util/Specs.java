/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.util;

import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.util.Arrays;
import org.springframework.data.jpa.domain.Specification;

/** Small building blocks for list filters; a null/blank value means "no filter". */
public final class Specs {

    private Specs() {
    }

    public static <T> Specification<T> all() {
        return (root, query, cb) -> cb.conjunction();
    }

    public static <T> Specification<T> eq(String field, Object value) {
        if (value == null || (value instanceof String s && s.isBlank())) {
            return all();
        }
        return (root, query, cb) -> cb.equal(root.get(field), value);
    }

    public static <T> Specification<T> textSearch(String text, String... fields) {
        if (text == null || text.isBlank()) {
            return all();
        }
        String like = "%" + text.trim().toLowerCase() + "%";
        return (root, query, cb) -> cb.or(Arrays.stream(fields)
                .map(f -> cb.like(cb.lower(root.get(f).as(String.class)), like))
                .toArray(Predicate[]::new));
    }

    public static <T> Specification<T> dateBetween(String field, LocalDate from, LocalDate to) {
        return (root, query, cb) -> {
            Predicate p = cb.conjunction();
            if (from != null) {
                p = cb.and(p, cb.greaterThanOrEqualTo(root.get(field), from));
            }
            if (to != null) {
                p = cb.and(p, cb.lessThanOrEqualTo(root.get(field), to));
            }
            return p;
        };
    }
}
