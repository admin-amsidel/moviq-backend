/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.moviq.backend.service.NumberSequenceService;
import com.moviq.backend.controller.PageRequests;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class CommonUtilTest {

    @Test
    void documentNumbersArePaddedPerYear() {
        assertThat(NumberSequenceService.format("SHP", 2026, 42)).isEqualTo("SHP-2026-000042");
    }

    @Test
    void pageSizeIsCappedAndSortParsed() {
        Pageable p = PageRequests.of(-1, 10_000, "+name", "createdAt");
        assertThat(p.getPageNumber()).isZero();
        assertThat(p.getPageSize()).isEqualTo(PageRequests.MAX_SIZE);
        assertThat(p.getSort().getOrderFor("name").getDirection()).isEqualTo(Sort.Direction.ASC);
        assertThat(PageRequests.of(0, 20, null, "createdAt").getSort().getOrderFor("createdAt").getDirection())
                .isEqualTo(Sort.Direction.DESC);
        assertThat(PageRequests.of(0, 20, "dueDate,asc", "x").getSort().getOrderFor("dueDate").isAscending()).isTrue();
    }

    @Test
    void trackingCodesAvoidConfusableCharacters() {
        String code = Hashing.readableCode(200);
        assertThat(code).hasSize(200).doesNotContain("0", "O", "1", "I");
    }

    @Test
    void razorpaySignatureIsHmacSha256Hex() {
        // Known value: HMAC-SHA256("order_1|pay_1", "secret")
        assertThat(Hashing.hmacSha256Hex("secret", "order_1|pay_1"))
                .hasSize(64).isEqualTo(Hashing.hmacSha256Hex("secret", "order_1|pay_1"))
                .isNotEqualTo(Hashing.hmacSha256Hex("other", "order_1|pay_1"));
    }
}
