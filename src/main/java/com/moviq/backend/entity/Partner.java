/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/** Customers, agents, carriers and vendors share one party record (spec 3.7, 3.8, 3.11). */
@Getter
@Setter
@Entity
@Table(name = "partner")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class Partner extends BrandedEntity {

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PartnerType type;

    /** INDIVIDUAL or CORPORATE. */
    @Column(nullable = false)
    private String category = "CORPORATE";

    @Column(name = "contact_name")
    private String contactName;

    private String email;
    private String phone;

    @Column(name = "tax_id")
    private String taxId;

    private String address;
    private String city;
    private String country;

    @Column(name = "credit_limit")
    private BigDecimal creditLimit;

    @Column(name = "payment_terms_days")
    private Integer paymentTermsDays;

    @Column(name = "commission_rate")
    private BigDecimal commissionRate;

    private String territory;

    /** ID proof number (Aadhaar, passport, company registration...). */
    @Column(name = "id_number", length = 40)
    private String idNumber;

    @Column(name = "bank_name", length = 100)
    private String bankName;

    @Column(name = "account_name", length = 150)
    private String accountName;

    @Column(name = "account_number", length = 30)
    private String accountNumber;

    @Column(length = 11)
    private String ifsc;

    @Column(name = "upi_id", length = 80)
    private String upiId;
    private String notes;

    @Column(nullable = false)
    private boolean active = true;
}
