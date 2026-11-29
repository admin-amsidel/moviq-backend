/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Builds a safe Pageable from query parameters: page size is capped and the sort field is required. */
public final class PageRequests {

    public static final int MAX_SIZE = 200;

    private PageRequests() {
    }

    public static Pageable of(int page, int size, String sort, String defaultSort) {
        String field = (sort == null || sort.isBlank()) ? defaultSort : sort;
        Sort.Direction direction = Sort.Direction.DESC;
        if (field.startsWith("-")) {
            field = field.substring(1);
        } else if (field.startsWith("+")) {
            field = field.substring(1);
            direction = Sort.Direction.ASC;
        } else if (field.contains(",")) {
            String[] parts = field.split(",");
            field = parts[0];
            direction = Sort.Direction.fromOptionalString(parts[1]).orElse(Sort.Direction.DESC);
        }
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_SIZE), Sort.by(direction, field));
    }
}
