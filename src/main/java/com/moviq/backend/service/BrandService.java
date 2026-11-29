/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.AccessDtos.BrandRef;
import com.moviq.backend.dto.BrandDtos.BrandDto;
import com.moviq.backend.dto.BrandDtos.BrandRequest;
import com.moviq.backend.dto.Option;
import com.moviq.backend.entity.Brand;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.AppUserRepository;
import com.moviq.backend.repository.BrandRepository;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.security.TenantContext;
import com.moviq.backend.util.Specs;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The company's brands, each with its details for the home page, its bank account for invoices, its Razorpay account
 * and its colours. Owners and all-brands admins add brands; an admin bound to a brand changes their own brand.
 */
@Service
@RequiredArgsConstructor
public class BrandService {

    /** The codes are also in brand-palette.ts in moviq-web, which shows them. */
    public static final Set<String> PALETTES = Set.of("LOGISTICS", "VIVID", "SOFT", "BOLD", "EARTH", "BLUSH");

    private final BrandRepository brands;
    private final AppUserRepository users;
    private final BrandAccess access;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<BrandDto> list() {
        return brands.findAllByOrderByCodeAsc().stream().map(b -> BrandDto.from(b, userCount(b.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public List<Option> options() {
        return access.mine().stream().map(b -> new Option(b.getId(), b.getCode(), b.getName())).toList();
    }

    @Transactional(readOnly = true)
    public List<BrandRef> refs() {
        return access.mine().stream().map(b -> new BrandRef(b.getId(), b.getCode(), b.getName(), b.getColorPalette(), b.getCurrency())).toList();
    }

    @Transactional(readOnly = true)
    public BrandDto get(UUID id) {
        return BrandDto.from(load(id), userCount(id));
    }

    @Transactional
    public BrandDto save(CurrentUser me, UUID id, BrandRequest req) {
        Brand b;
        if (id == null) {
            if (!me.allBrands()) {
                throw ApiException.forbidden("Only owners and all-brands admins can add brands");
            }
            b = new Brand();
        } else {
            b = load(id);
            access.requireManager(me, id);
        }
        String code = req.code().strip().toUpperCase(Locale.ROOT);
        if ((id == null || !code.equalsIgnoreCase(b.getCode())) && brands.existsByCodeIgnoreCase(code)) {
            throw ApiException.conflict("Brand " + code + " already exists");
        }
        if (req.colorPalette() != null && !req.colorPalette().isBlank() && !PALETTES.contains(req.colorPalette())) {
            throw ApiException.badRequest("Unknown colour palette " + req.colorPalette());
        }
        if (id != null && Boolean.FALSE.equals(req.active()) && b.isActive() && !me.allBrands()) {
            throw ApiException.forbidden("Only owners can switch a brand off");
        }
        b.setCode(code);
        b.setName(req.name().strip());
        b.setActive(req.active() == null || req.active());
        b.setCategory(blank(req.category()));
        b.setTagline(blank(req.tagline()));
        b.setAbout(blank(req.about()));
        b.setAddress(blank(req.address()));
        b.setGstNumber(req.gstNumber() == null ? null : blank(req.gstNumber().toUpperCase(Locale.ROOT)));
        b.setContactNumber(blank(req.contactNumber()));
        b.setEmail(blank(req.email()));
        b.setWebsite(blank(req.website()));
        b.setCurrency(req.currency() == null || req.currency().isBlank() ? "INR" : req.currency());
        b.setColorPalette(blank(req.colorPalette()));
        b.setTimeZone(blank(req.timeZone()));
        b.setOwners(blank(req.owners()));
        b.setLaunchedDate(req.launchedDate());
        b.setBankName(blank(req.bankName()));
        b.setAccountName(blank(req.accountName()));
        b.setAccountNumber(req.accountNumber() == null ? null : blank(req.accountNumber().replace(" ", "")));
        b.setIfsc(req.ifsc() == null ? null : blank(req.ifsc().toUpperCase(Locale.ROOT)));
        b.setUpiId(blank(req.upiId()));
        b.setRazorpayKeyId(blank(req.razorpayKeyId()));
        if (req.razorpayKeySecret() != null && !req.razorpayKeySecret().isBlank()) {
            b.setRazorpayKeySecret(req.razorpayKeySecret().strip());
        }
        if (b.getRazorpayKeyId() == null) {
            b.setRazorpayKeySecret(null);
        }
        Brand saved = brands.save(b);
        audit.record(id == null ? "BRAND_CREATED" : "BRAND_UPDATED", "Brand", saved.getId(), saved.getCode() + " " + saved.getName());
        return BrandDto.from(saved, id == null ? 0 : userCount(saved.getId()));
    }

    private long userCount(UUID brandId) {
        return users.countByCompanyIdAndBrandId(TenantContext.require(), brandId);
    }

    private Brand load(UUID id) {
        return brands.findOne(Specs.eq("id", id)).orElseThrow(() -> ResourceNotFoundException.of("Brand", id));
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
