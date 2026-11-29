/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/** A change of an invoice with its total and status afterwards. */
@Getter
@Setter
@Entity
@Table(name = "invoice_history")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class InvoiceHistory extends BrandedEntity {

    @Column(name = "invoice_id", nullable = false, updatable = false)
    private UUID invoiceId;

    @Column(name = "action", nullable = false, length = 30)
    private String action;

    @Column(name = "summary", length = 1000)
    private String summary;

    @Column(name = "total")
    private BigDecimal total;

    @Column(name = "status", length = 20)
    private String status;

    @Column(name = "username", length = 120)
    private String username;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
}
