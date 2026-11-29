/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.entity.Brand;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.repository.BrandRepository;
import com.moviq.backend.security.BrandContext;
import com.moviq.backend.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Which brand someone works with, as Company Portal's TradeAccess: owners and people without a brand see every brand
 * (or the one they picked at the top of the portal); anyone else only their own brand. Lists are already limited by the
 * brand filter; this class decides the brand of new records and checks records loaded by id.
 */
@Component
@RequiredArgsConstructor
public class BrandAccess {

    private final BrandRepository brands;

    /** The active brands I may pick (already limited by the brand filter). */
    @Transactional(readOnly = true)
    public List<Brand> mine() {
        return brands.findAllByOrderByCodeAsc().stream().filter(Brand::isActive).toList();
    }

    /**
     * The brand a new record goes to: the one asked for (all-brands users may choose), else the one picked at the top of
     * the portal, else my own; someone who may use several brands must choose when nothing says which.
     */
    @Transactional(readOnly = true)
    public UUID brandFor(UUID requested) {
        UUID bound = BrandContext.bound().orElse(null);
        if (bound != null) {
            if (requested != null && !requested.equals(bound)) {
                throw ApiException.forbidden("You can only work with your own brand");
            }
            return bound;
        }
        UUID id = requested != null ? requested : BrandContext.picked().orElse(null);
        if (id == null) {
            List<Brand> list = mine();
            if (list.size() == 1) {
                return list.getFirst().getId();
            }
            throw ApiException.badRequest("Choose the brand (at the top of the portal, or in the form)");
        }
        Brand b = brands.findById(id).orElseThrow(() -> ApiException.badRequest("Brand not found"));
        if (!b.isActive()) {
            throw ApiException.badRequest("Brand " + b.getCode() + " is switched off");
        }
        return id;
    }

    /** 403 unless the record's brand is one I may work with now. */
    public void check(UUID brandId) {
        UUID scope = BrandContext.filterValue();
        if (!BrandContext.ALL.equals(scope) && !scope.equals(brandId)) {
            throw ApiException.forbidden("This belongs to another brand");
        }
    }

    /** Two records that must be of the same brand (a shipment and its vehicle, a bin and its product...). */
    public void same(UUID expected, UUID actual, String what) {
        if (expected != null && actual != null && !expected.equals(actual)) {
            throw ApiException.badRequest(what + " belongs to another brand");
        }
    }

    /** A brand's short code for document numbers. */
    @Transactional(readOnly = true)
    public String code(UUID brandId) {
        return brands.findById(brandId).map(Brand::getCode).orElse("XX");
    }

    @Transactional(readOnly = true)
    public Brand brand(UUID brandId) {
        return brands.findById(brandId).orElseThrow(() -> ApiException.badRequest("Brand not found"));
    }

    /** May this person create or change people and settings of this brand? */
    public void requireManager(CurrentUser me, UUID brandId) {
        if (!me.allBrands() && !me.brandId().equals(brandId)) {
            throw ApiException.forbidden("This belongs to another brand");
        }
    }
}
