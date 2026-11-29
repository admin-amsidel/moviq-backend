/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.Option;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.PartnerDtos.PartnerDto;
import com.moviq.backend.dto.PartnerDtos.PartnerRequest;
import com.moviq.backend.entity.Partner;
import com.moviq.backend.entity.PartnerType;
import com.moviq.backend.exception.BusinessRuleException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.PartnerRepository;
import com.moviq.backend.util.Specs;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Customers, agents, carriers and vendors of a brand, with their contact and bank details. */
@Service
@RequiredArgsConstructor
public class PartnerService {

    private final PartnerRepository partners;
    private final NumberSequenceService sequences;
    private final BrandAccess brands;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<PartnerDto> list(PartnerType type, String q, Boolean active, Pageable pageable) {
        Specification<Partner> spec = Specs.<Partner>eq("type", type)
                .and(Specs.eq("active", active))
                .and(Specs.textSearch(q, "code", "name", "email", "contactName", "city", "phone"));
        return PageResponse.of(partners.findAll(spec, pageable), PartnerDto::from);
    }

    @Transactional(readOnly = true)
    public List<Option> options(PartnerType type) {
        return partners.findByTypeAndActiveTrueOrderByNameAsc(type).stream().map(p -> new Option(p.getId(), p.getCode(), p.getName())).toList();
    }

    @Transactional(readOnly = true)
    public PartnerDto get(UUID id) {
        return PartnerDto.from(load(id));
    }

    @Transactional
    public PartnerDto save(UUID id, PartnerRequest req) {
        Partner p;
        if (id == null) {
            p = new Partner();
            p.setType(req.type());
            p.setBrandId(brands.brandFor(req.brandId()));
            p.setCode(sequences.next(req.type().prefix(), brands.code(p.getBrandId())));
        } else {
            p = load(id);
            if (p.getType() != req.type()) {
                throw new BusinessRuleException("TYPE_CHANGE", "A partner's type cannot be changed");
            }
        }
        p.setName(req.name().trim());
        p.setCategory(req.category() == null ? "CORPORATE" : req.category());
        p.setContactName(blank(req.contactName()));
        p.setEmail(blank(req.email()));
        p.setPhone(blank(req.phone()));
        p.setTaxId(blank(req.taxId()));
        p.setIdNumber(blank(req.idNumber()));
        p.setAddress(blank(req.address()));
        p.setCity(blank(req.city()));
        p.setCountry(blank(req.country()));
        p.setCreditLimit(req.creditLimit());
        p.setPaymentTermsDays(req.paymentTermsDays());
        p.setCommissionRate(req.commissionRate());
        p.setTerritory(blank(req.territory()));
        p.setBankName(blank(req.bankName()));
        p.setAccountName(blank(req.accountName()));
        p.setAccountNumber(req.accountNumber() == null ? null : blank(req.accountNumber().replace(" ", "")));
        p.setIfsc(req.ifsc() == null ? null : blank(req.ifsc().toUpperCase(Locale.ROOT)));
        p.setUpiId(blank(req.upiId()));
        p.setNotes(blank(req.notes()));
        p.setActive(req.active() == null || req.active());
        Partner saved = partners.save(p);
        audit.record(id == null ? "PARTNER_CREATED" : "PARTNER_UPDATED", "Partner", saved.getId(), saved.getCode() + " " + saved.getName());
        return PartnerDto.from(saved);
    }

    private Partner load(UUID id) {
        return partners.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Partner", id));
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
