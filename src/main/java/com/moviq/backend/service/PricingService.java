/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.PricingDtos.PricingRuleDto;
import com.moviq.backend.dto.PricingDtos.PricingRuleRequest;
import com.moviq.backend.dto.PricingDtos.Quote;
import com.moviq.backend.dto.PricingDtos.QuoteLine;
import com.moviq.backend.dto.PricingDtos.QuoteRequest;
import com.moviq.backend.entity.ConfigList;
import com.moviq.backend.entity.Partner;
import com.moviq.backend.entity.PartnerType;
import com.moviq.backend.entity.PricingRule;
import com.moviq.backend.entity.TransferMode;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.BusinessRuleException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.PartnerRepository;
import com.moviq.backend.repository.PricingRuleRepository;
import com.moviq.backend.security.BrandContext;
import com.moviq.backend.util.Specs;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rate cards (pricing models) and the automatic price of a package: every active card of the brand whose type of
 * transfer, vehicle / unit type, courier / service provider and dates fit is priced, and the cheapest total is the best.
 * An empty transfer, unit type or provider on a card means "any".
 */
@Service
@RequiredArgsConstructor
public class PricingService {

    private final PricingRuleRepository rules;
    private final PartnerRepository partners;
    private final ConfigService config;
    private final BrandAccess brands;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<PricingRuleDto> list(TransferMode mode, String q, Boolean active, Pageable pageable) {
        Page<PricingRule> page = rules.findAll(Specs.<PricingRule>eq("transferMode", mode).and(Specs.textSearch(q, "name", "unitKind"))
                .and(Specs.eq("active", active)), pageable);
        Map<UUID, String> names = carrierNames(page.getContent().stream().map(PricingRule::getCarrierId).toList());
        return PageResponse.of(page, r -> PricingRuleDto.from(r, names.get(r.getCarrierId())));
    }

    @Transactional(readOnly = true)
    public PricingRuleDto get(UUID id) {
        PricingRule r = load(id);
        return PricingRuleDto.from(r, carrierNames(java.util.Collections.singletonList(r.getCarrierId())).get(r.getCarrierId()));
    }

    @Transactional
    public PricingRuleDto save(UUID id, PricingRuleRequest req) {
        PricingRule r = id == null ? new PricingRule() : load(id);
        if (id == null) {
            r.setBrandId(brands.brandFor(req.brandId()));
        }
        if (req.validFrom() != null && req.validTo() != null && req.validTo().isBefore(req.validFrom())) {
            throw ApiException.badRequest("The rate card cannot end before it starts");
        }
        if (req.carrierId() != null) {
            carrier(req.carrierId(), r.getBrandId());
        }
        String before = id == null ? null : describe(r);
        r.setName(req.name().trim());
        r.setTransferMode(req.transferMode());
        r.setUnitKind(req.unitKind() == null || req.unitKind().isBlank() ? null
                : config.require(ConfigList.UNIT_KIND, req.unitKind(), r.getBrandId()).getCode());
        r.setCarrierId(req.carrierId());
        r.setValidFrom(req.validFrom());
        r.setValidTo(req.validTo());
        r.setPerKg(nz(req.perKg()));
        r.setPerCbm(nz(req.perCbm()));
        r.setPackingCharge(nz(req.packingCharge()));
        r.setLabourCharge(nz(req.labourCharge()));
        r.setTransportCharge(nz(req.transportCharge()));
        r.setMinCharge(nz(req.minCharge()));
        r.setCurrency(req.currency() == null || req.currency().isBlank() ? brands.brand(r.getBrandId()).getCurrency() : req.currency());
        r.setActive(req.active() == null || req.active());
        r.setNotes(req.notes() == null || req.notes().isBlank() ? null : req.notes().trim());
        PricingRule saved = rules.save(r);
        String after = describe(saved);
        audit.record(id == null ? "PRICING_ADDED" : "PRICING_CHANGED", "Pricing", saved.getId(),
                id == null ? after : before.equals(after) ? saved.getName() : before + " -> " + after);
        return get(saved.getId());
    }

    /** Every fitting rate card's charges for the package, the cheapest first; NO_PRICE when none fits. */
    @Transactional(readOnly = true)
    public Quote quote(QuoteRequest req) {
        UUID brand = req.brandId() != null ? req.brandId() : BrandContext.bound().or(BrandContext::picked).orElse(null);
        if (brand != null) {
            brands.check(brand);
        }
        LocalDate date = req.date() == null ? LocalDate.now() : req.date();
        List<QuoteLine> lines = matches(brand, req.transferMode(), req.unitKind(), req.carrierId(), date, req.weightKg(), req.volumeCbm());
        if (lines.isEmpty()) {
            throw new BusinessRuleException("NO_PRICE", "No rate card fits " + req.transferMode().name().toLowerCase().replace('_', ' ')
                    + (req.unitKind() == null || req.unitKind().isBlank() ? "" : " by " + req.unitKind().toLowerCase())
                    + (req.carrierId() == null ? "" : " with this provider") + " on " + date
                    + ". Add one on the Pricing page, or enter the charges by hand (manual pricing).");
        }
        return new Quote(lines.getFirst(), lines);
    }

    /** The fitting rate cards priced for a weight and volume, the cheapest total first (empty when none fits). */
    @Transactional(readOnly = true)
    public List<QuoteLine> matches(UUID brand, TransferMode mode, String unitKind, UUID carrierId, LocalDate date, BigDecimal weightKg,
            BigDecimal volumeCbm) {
        BigDecimal w = weightKg == null ? BigDecimal.ZERO : weightKg;
        BigDecimal v = volumeCbm == null ? BigDecimal.ZERO : volumeCbm;
        List<PricingRule> fit = rules.findByActiveTrue().stream()
                .filter(r -> brand == null || brand.equals(r.getBrandId()))
                .filter(r -> r.getTransferMode() == null || r.getTransferMode() == mode)
                .filter(r -> r.getUnitKind() == null || unitKind == null || unitKind.isBlank() || r.getUnitKind().equalsIgnoreCase(unitKind))
                .filter(r -> r.getCarrierId() == null || carrierId == null || r.getCarrierId().equals(carrierId))
                .filter(r -> r.appliesOn(date))
                .toList();
        Map<UUID, String> names = carrierNames(fit.stream().map(PricingRule::getCarrierId).toList());
        return fit.stream().map(r -> line(r, w, v, names.get(r.getCarrierId())))
                .sorted(Comparator.comparing(QuoteLine::total).thenComparing(QuoteLine::ruleName))
                .toList();
    }

    public static QuoteLine line(PricingRule r, BigDecimal w, BigDecimal v, String carrierName) {
        BigDecimal subtotal = r.subtotal(w, v);
        BigDecimal total = r.total(w, v);
        return new QuoteLine(r.getId(), r.getName(), r.getTransferMode(), r.getUnitKind(), r.getCarrierId(), carrierName, r.getValidFrom(),
                r.getValidTo(), r.getPerKg(), r.getPerCbm(), r.weightCharge(w), r.volumeCharge(v), r.freight(w, v), r.getPackingCharge(),
                r.getLabourCharge(), r.getTransportCharge(), subtotal, r.getMinCharge(), total.compareTo(subtotal) > 0, total, r.getCurrency());
    }

    /** A courier / service provider: a CARRIER partner of the brand. */
    public Partner carrier(UUID id, UUID brandId) {
        Partner p = partners.findById(id).orElseThrow(() -> ApiException.badRequest("Courier / service provider not found"));
        brands.same(brandId, p.getBrandId(), "The courier / service provider");
        if (p.getType() != PartnerType.CARRIER) {
            throw ApiException.badRequest(p.getName() + " is not a carrier (courier / service provider)");
        }
        return p;
    }

    public Map<UUID, String> carrierNames(Collection<UUID> ids) {
        List<UUID> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        return wanted.isEmpty() ? new java.util.HashMap<>()
                : partners.findAllById(wanted).stream().collect(Collectors.toMap(Partner::getId, Partner::getName, (a, b) -> a));
    }

    private PricingRule load(UUID id) {
        return rules.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Pricing rule", id));
    }

    private static String describe(PricingRule r) {
        return r.getName() + " [" + (r.getTransferMode() == null ? "any" : r.getTransferMode()) + "/" + (r.getUnitKind() == null ? "any" : r.getUnitKind())
                + " " + r.getValidFrom() + ".." + r.getValidTo() + " kg " + r.getPerKg() + " m3 " + r.getPerCbm() + " pack " + r.getPackingCharge()
                + " lab " + r.getLabourCharge() + " trn " + r.getTransportCharge() + " min " + r.getMinCharge() + " " + r.getCurrency() + "]";
    }

    private static BigDecimal nz(BigDecimal b) {
        return b == null ? BigDecimal.ZERO : b;
    }
}
