/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.util;

import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/** Row-scope filters for external users. Unlike {@link Specs#eq}, a missing value matches nothing. */
public final class Scopes {

    private Scopes() {
    }

    public static <T> Specification<T> ownedBy(String field, UUID value) {
        if (value == null) {
            return (root, query, cb) -> cb.disjunction();
        }
        return (root, query, cb) -> cb.equal(root.get(field), value);
    }

    public static <T> Specification<T> none() {
        return (root, query, cb) -> cb.disjunction();
    }
}
