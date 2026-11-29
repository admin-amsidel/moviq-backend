/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import com.moviq.backend.security.BrandFilterResolver;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

/**
 * A brand (business line) of the company that runs its own logistics: its customers, fleet, warehouses, shipments and
 * invoices are its own. Owners and all-brands admins work across brands; everyone else inside one.
 * The brand filter is defined here, once, and switched on for every session.
 */
@Getter
@Setter
@Entity
@Table(name = "brand")
@FilterDef(name = BrandFilter.NAME, autoEnabled = true, applyToLoadByKey = true,
        parameters = @ParamDef(name = BrandFilter.PARAM, type = UUID.class, resolver = BrandFilterResolver.class))
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION_ON_ID, deduceAliasInjectionPoints = false)
public class Brand extends BaseEntity {

    /** Short code, also part of document numbers (SHP-NX-2026-000001). */
    @Column(nullable = false, length = 10)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false)
    private boolean active = true;

    /** What it does: Freight forwarding, Warehousing, Courier, Cold chain... */
    @Column(length = 60)
    private String category;

    /** A line under the name on the home page. */
    @Column(length = 200)
    private String tagline;

    /** A short description for the home page. */
    @Column(length = 1000)
    private String about;

    @Column(length = 500)
    private String address;

    @Column(length = 150)
    private String website;

    /** Bank details printed on its invoices. */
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

    /** GSTIN, 15 characters. */
    @Column(name = "gst_number", length = 15)
    private String gstNumber;

    /** When its logo was uploaded or replaced; empty = no logo. */
    @Column(name = "logo_updated_at")
    private java.time.Instant logoUpdatedAt;

    @Column(name = "contact_number", length = 20)
    private String contactNumber;

    @Column(length = 150)
    private String email;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    /** The colours its people see the portal in, a code such as EARTH; null = the standard look. */
    @Column(name = "color_palette", length = 20)
    private String colorPalette;

    @Column(name = "time_zone", length = 50)
    private String timeZone;

    /** The owners' names, comma separated. */
    @Column(length = 500)
    private String owners;

    @Column(name = "launched_date")
    private LocalDate launchedDate;

    /** The brand's own Razorpay account for invoices paid online; empty = the company's default account. */
    @Column(name = "razorpay_key_id", length = 40)
    private String razorpayKeyId;

    /** Never sent out: only saved and used to call Razorpay. */
    @Column(name = "razorpay_key_secret", length = 100)
    private String razorpayKeySecret;

    public boolean razorpayReady() {
        return razorpayKeyId != null && !razorpayKeyId.isBlank() && razorpayKeySecret != null && !razorpayKeySecret.isBlank();
    }
}
