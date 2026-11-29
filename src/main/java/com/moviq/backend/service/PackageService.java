/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.PackagingDtos.HistoryDto;
import com.moviq.backend.dto.PackagingDtos.LegDto;
import com.moviq.backend.dto.PackagingDtos.LegRequest;
import com.moviq.backend.dto.PackagingDtos.PackageDetail;
import com.moviq.backend.dto.PackagingDtos.PackageQuote;
import com.moviq.backend.dto.PackagingDtos.PackageQuoteRequest;
import com.moviq.backend.dto.PackagingDtos.PackageRequest;
import com.moviq.backend.dto.PackagingDtos.PackageRow;
import com.moviq.backend.dto.PackagingDtos.StationRef;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.PricingDtos.Quote;
import com.moviq.backend.dto.PricingDtos.QuoteLine;
import com.moviq.backend.dto.PricingDtos.QuoteRequest;
import com.moviq.backend.entity.Brand;
import com.moviq.backend.entity.CargoPackage;
import com.moviq.backend.entity.ChargeMethod;
import com.moviq.backend.entity.ConfigItem;
import com.moviq.backend.entity.ConfigList;
import com.moviq.backend.entity.PackageHistory;
import com.moviq.backend.entity.PackageLeg;
import com.moviq.backend.entity.PackageStatus;
import com.moviq.backend.entity.Partner;
import com.moviq.backend.entity.PartnerType;
import com.moviq.backend.entity.Priority;
import com.moviq.backend.entity.Product;
import com.moviq.backend.entity.Role;
import com.moviq.backend.entity.Station;
import com.moviq.backend.entity.TransferMode;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.BusinessRuleException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.CargoPackageRepository;
import com.moviq.backend.repository.PackageHistoryRepository;
import com.moviq.backend.repository.PackageLegRepository;
import com.moviq.backend.repository.PartnerRepository;
import com.moviq.backend.repository.ProductRepository;
import com.moviq.backend.repository.StationRepository;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.util.Specs;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Packaging management: a package for a product (or anything described), its customer, supplier, consignor and
 * consignee, its route (from / to, stations, types of transfer, legs, schedule) and its charge, typed in (manual:
 * packing + labour + transport) or from the best fitting rate card (automatic: weight + volume + packing + labour +
 * transport, never below the card's minimum). The automatic charge is always worked out again here from the rate card
 * the person picked; the browser's figures are never trusted. Every change is kept in the package's history and in
 * the audit log.
 */
@Service
@RequiredArgsConstructor
public class PackageService {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale.ENGLISH);

    private final CargoPackageRepository packages;
    private final PackageLegRepository legs;
    private final PackageHistoryRepository history;
    private final StationRepository stations;
    private final ProductRepository products;
    private final PartnerRepository partners;
    private final PricingService pricing;
    private final ConfigService config;
    private final BrandAccess brands;
    private final NumberSequenceService numbers;
    private final AuditService audit;
    private final BundleService bundleService;

    // ------------------------------------------------------------------ reading

    @Transactional(readOnly = true)
    public PageResponse<PackageRow> list(String q, PackageStatus status, Priority priority, TransferMode mode, UUID customerId,
            Pageable pageable) {
        CurrentUser me = CurrentUser.get();
        UUID customer = customerId;
        if (me.role() == Role.CUSTOMER) {
            // a customer sees only their own packages
            customer = me.partnerId();
            if (customer == null) {
                return PageResponse.of(Page.empty(pageable), p -> null);
            }
        }
        Specification<CargoPackage> spec = Specs.<CargoPackage>textSearch(q, "packageCode", "productCode", "description", "consigneeName",
                        "consignorName", "origin", "destination", "productOwner")
                .and(Specs.eq("status", status)).and(Specs.eq("priority", priority)).and(Specs.eq("customerId", customer));
        if (mode != null) {
            spec = spec.and((root, query, cb) -> cb.like(cb.concat(cb.concat(",", root.get("transferModes")), ","), "%," + mode.name() + ",%"));
        }
        Page<CargoPackage> page = packages.findAll(spec, pageable);
        Map<UUID, String> names = partnerNames(page.getContent().stream().map(CargoPackage::getCustomerId).toList());
        Map<UUID, Station> st = stationsOf(page.getContent().stream()
                .flatMap(p -> Stream.of(p.getStartStationId(), p.getDestinationStationId())).toList());
        return PageResponse.of(page, p -> new PackageRow(p.getId(), p.getBrandId(), p.getPackageCode(), p.getStatus(), p.getProductCode(),
                p.getDescription(), names.get(p.getCustomerId()), p.getConsigneeName(), p.getOrigin(), p.getDestination(),
                code(st.get(p.getStartStationId())), code(st.get(p.getDestinationStationId())), List.copyOf(p.modes()), p.getPriority(),
                p.getPickupAt(), p.getExpectedDeliveryAt(), p.getWeightKg(), p.getVolumeCbm(), p.getChargeMethod(), p.getTotalCharge(),
                p.getCurrency(), p.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public PackageDetail get(UUID id) {
        return detail(load(id));
    }

    /** What a package's QR code or barcode opens. */
    @Transactional(readOnly = true)
    public PackageDetail byCode(String code) {
        String c = code == null ? "" : code.trim();
        // a QR code holds a link ending in the code; a barcode holds the code itself
        int slash = c.lastIndexOf('/');
        if (slash >= 0) {
            c = c.substring(slash + 1);
        }
        CargoPackage p = packages.findByPackageCodeIgnoreCase(c)
                .orElseThrow(() -> new ResourceNotFoundException("No package " + code + " (in the brands you can see)"));
        return detail(mine(p));
    }

    /** The automatic price for a package being filled in: every fitting rate card, the cheapest first. */
    @Transactional(readOnly = true)
    public PackageQuote quote(PackageQuoteRequest req) {
        UUID brand = brands.brandFor(req.brandId());
        LocalDate date = req.date() == null ? LocalDate.now(zone(brands.brand(brand))) : req.date();
        Quote q = pricing.quote(new QuoteRequest(brand, req.transferMode(), blank(req.unitKind()), req.carrierId(), date, req.weightKg(),
                req.volumeCbm()));
        return new PackageQuote(q.best(), q.options());
    }

    // ------------------------------------------------------------------ changing

    @Transactional
    public PackageDetail save(UUID id, PackageRequest req) {
        CargoPackage p = id == null ? new CargoPackage() : load(id);
        if (id != null && !p.getStatus().editable()) {
            throw ApiException.badRequest("Package " + p.getPackageCode() + " is " + p.getStatus().name().toLowerCase().replace('_', ' ')
                    + (p.getStatus() == PackageStatus.BOOKED ? "; take it off its booking to change it" : "; it can no longer be changed"));
        }
        if (id == null) {
            p.setBrandId(brands.brandFor(req.brandId()));
        }
        UUID brand = p.getBrandId();
        Brand b = brands.brand(brand);
        Map<String, String> before = id == null ? null : snapshot(p, legs.findByPackageIdOrderBySeqAsc(p.getId()), b);

        // product & package
        Product product = null;
        if (req.productId() != null) {
            product = products.findById(req.productId()).orElseThrow(() -> ApiException.badRequest("Product not found"));
            brands.same(brand, product.getBrandId(), "The product");
        }
        p.setProductId(product == null ? null : product.getId());
        p.setProductCode(product != null ? product.getCode() : upper(req.productCode()));
        p.setDescription(blank(req.description()) != null ? blank(req.description()) : product == null ? null : product.getName());
        if (p.getProductCode() == null && p.getDescription() == null) {
            throw ApiException.badRequest("Choose a product, or describe what the package holds");
        }
        p.setQuantity(req.quantity() == null ? BigDecimal.ONE : req.quantity());
        p.setSupplierId(req.supplierId() == null ? null : partner(req.supplierId(), brand, PartnerType.VENDOR, "supplier").getId());
        p.setCustomerId(partner(req.customerId(), brand, PartnerType.CUSTOMER, "customer").getId());
        p.setProductOwner(blank(req.productOwner()));
        p.setConsignorName(req.consignorName().trim());
        p.setConsignorAddress(blank(req.consignorAddress()));
        p.setConsignorIdNo(blank(req.consignorIdNo()));
        p.setConsigneeName(req.consigneeName().trim());
        p.setConsigneePhone(blank(req.consigneePhone()));
        p.setConsigneeAddress(req.consigneeAddress().trim());

        // route & schedule
        p.setOrigin(blank(req.origin()));
        p.setDestination(blank(req.destination()));
        p.setPriority(req.priority() == null ? Priority.NORMAL : req.priority());
        p.setStartStationId(station(req.startStationId(), brand));
        p.setDestinationStationId(station(req.destinationStationId(), brand));
        if (p.getStartStationId() != null && p.getStartStationId().equals(p.getDestinationStationId())) {
            throw ApiException.badRequest("The starting and destination stations are the same");
        }
        if (req.pickupAt() != null && req.expectedDeliveryAt() != null && req.expectedDeliveryAt().isBefore(req.pickupAt())) {
            throw ApiException.badRequest("The expected delivery is before the pickup");
        }
        p.setPickupAt(req.pickupAt());
        p.setExpectedDeliveryAt(req.expectedDeliveryAt());
        List<PackageLeg> newLegs = legs(req.legs(), brand);
        Set<TransferMode> modes = new LinkedHashSet<>(req.transferModes());
        newLegs.forEach(l -> modes.add(l.getTransferMode()));
        p.setModes(modes);

        // weight, volume and charge
        p.setWeightKg(req.weightKg());
        p.setVolumeCbm(req.volumeCbm());
        p.setChargeMethod(req.chargeMethod());
        p.setUnitKind(blank(req.unitKind()) == null ? null : config.require(ConfigList.UNIT_KIND, req.unitKind(), brand).getCode());
        p.setCarrierId(req.carrierId() == null ? null : pricing.carrier(req.carrierId(), brand).getId());
        if (req.chargeMethod() == ChargeMethod.MANUAL) {
            manual(p, req, b);
        } else {
            automatic(p, req, modes, b);
        }
        p.setNotes(blank(req.notes()));
        if (id == null) {
            p.setPackageCode(numbers.next("PKG", b.getCode()));
        }
        CargoPackage saved = packages.save(p);

        if (id != null) {
            legs.deleteByPackage(saved.getId());
        }
        int seq = 0;
        for (PackageLeg l : newLegs) {
            l.setPackageId(saved.getId());
            l.setSeq(++seq);
            l.setBrandId(brand);
        }
        legs.saveAll(newLegs);

        if (id == null) {
            String what = "Registered " + (saved.getDescription() != null ? saved.getDescription() : saved.getProductCode()) + " for "
                    + partnerNames(List.of(saved.getCustomerId())).get(saved.getCustomerId()) + "; "
                    + chargeText(saved) + (saved.getChargeMethod() == ChargeMethod.AUTO ? " from rate card " + saved.getPricingRuleName() : " (manual)");
            record(saved, "CREATED", what);
            audit.record("PACKAGE_ADDED", "Package", saved.getId(), saved.getPackageCode() + ": " + what);
        } else {
            Map<String, String> after = snapshot(saved, newLegs, b);
            List<String> changes = new ArrayList<>();
            after.forEach((k, v) -> {
                if (!Objects.equals(before.get(k), v)) {
                    changes.add(k + ": " + dash(before.get(k)) + " → " + dash(v));
                }
            });
            if (!changes.isEmpty()) {
                boolean onlyCharge = changes.stream().allMatch(c -> c.startsWith("Charge") || c.startsWith("Rate card") || c.startsWith("Pricing"));
                String what = String.join("; ", changes);
                record(saved, onlyCharge ? "REPRICED" : "UPDATED", what);
                audit.record("PACKAGE_CHANGED", "Package", saved.getId(), saved.getPackageCode() + ": " + what);
                // its bundles' totals follow
                bundleService.packageChanged(saved, what);
            }
        }
        return detail(saved);
    }

    @Transactional
    public PackageDetail cancel(UUID id, String reason) {
        CargoPackage p = load(id);
        if (!p.getStatus().editable()) {
            throw ApiException.badRequest("Package " + p.getPackageCode() + " is already " + p.getStatus().name().toLowerCase());
        }
        if (p.getBookingId() != null) {
            throw ApiException.badRequest("Package " + p.getPackageCode() + " is on a booking; cancel it there");
        }
        p.setStatus(PackageStatus.CANCELLED);
        CargoPackage saved = packages.save(p);
        String why = blank(reason) == null ? "Cancelled" : "Cancelled: " + reason.trim();
        record(saved, "CANCELLED", why);
        bundleService.packageCancelled(saved);
        audit.record("PACKAGE_CANCELLED", "Package", saved.getId(), saved.getPackageCode() + ": " + why);
        return detail(saved);
    }

    // ------------------------------------------------------------------ charges

    /** Manual: packing + labour + transport, in the chosen currency (the brand's by default). */
    private void manual(CargoPackage p, PackageRequest req, Brand b) {
        p.setPricingRuleId(null);
        p.setPricingRuleName(null);
        p.setPricingMode(null);
        p.setWeightCharge(BigDecimal.ZERO);
        p.setVolumeCharge(BigDecimal.ZERO);
        p.setPackingCharge(money(req.packingCharge()));
        p.setLabourCharge(money(req.labourCharge()));
        p.setTransportCharge(money(req.transportCharge()));
        p.setMinChargeApplied(false);
        p.setTotalCharge(p.getPackingCharge().add(p.getLabourCharge()).add(p.getTransportCharge()));
        p.setCurrency(blank(req.currency()) == null ? b.getCurrency() : req.currency());
    }

    /**
     * Automatic: the rate cards of the brand that fit the type of transfer, unit type, provider and pickup date, priced for
     * the weight and volume; the one the person picked (it must still fit), else the cheapest.
     */
    private void automatic(CargoPackage p, PackageRequest req, Set<TransferMode> modes, Brand b) {
        if (p.getWeightKg() == null) {
            throw ApiException.badRequest("Enter the package weight for automatic pricing");
        }
        TransferMode mode = req.pricingMode();
        if (mode == null) {
            if (modes.size() != 1) {
                throw ApiException.badRequest("Choose which type of transfer to price the package for");
            }
            mode = modes.iterator().next();
        }
        if (!modes.contains(mode)) {
            throw ApiException.badRequest("Price the package for one of its transportation modes (" + modes.stream().map(Enum::name)
                    .map(s -> s.toLowerCase().replace('_', ' ')).collect(Collectors.joining(", ")) + ")");
        }
        LocalDate date = p.getPickupAt() == null ? LocalDate.now(zone(b)) : p.getPickupAt().atZone(zone(b)).toLocalDate();
        List<QuoteLine> lines = pricing.matches(b.getId(), mode, p.getUnitKind(), p.getCarrierId(), date, p.getWeightKg(), p.getVolumeCbm());
        if (lines.isEmpty()) {
            throw new BusinessRuleException("NO_PRICE", "No rate card fits " + mode.name().toLowerCase().replace('_', ' ')
                    + (p.getUnitKind() == null ? "" : " by " + p.getUnitKind().toLowerCase()) + (p.getCarrierId() == null ? "" : " with this provider")
                    + " on " + date + ". Switch to manual pricing, or add a rate card on the Pricing page.");
        }
        QuoteLine chosen = req.pricingRuleId() == null ? lines.getFirst() : lines.stream().filter(l -> l.ruleId().equals(req.pricingRuleId()))
                .findFirst().orElseThrow(() -> ApiException.badRequest(
                        "The chosen rate card does not fit this package any more (transfer, unit type, provider or pickup date changed). Price it again."));
        p.setPricingRuleId(chosen.ruleId());
        p.setPricingRuleName(chosen.ruleName());
        p.setPricingMode(mode);
        p.setWeightCharge(chosen.weightCharge());
        p.setVolumeCharge(chosen.volumeCharge());
        p.setPackingCharge(chosen.packingCharge());
        p.setLabourCharge(chosen.labourCharge());
        p.setTransportCharge(chosen.transportCharge());
        p.setMinChargeApplied(chosen.minApplied());
        p.setTotalCharge(chosen.total());
        p.setCurrency(chosen.currency());
    }

    // ------------------------------------------------------------------ helpers

    private List<PackageLeg> legs(List<LegRequest> requests, UUID brand) {
        List<PackageLeg> out = new ArrayList<>();
        if (requests == null) {
            return out;
        }
        int n = 0;
        for (LegRequest r : requests) {
            n++;
            if (r.plannedDeparture() != null && r.plannedArrival() != null && r.plannedArrival().isBefore(r.plannedDeparture())) {
                throw ApiException.badRequest("Leg " + n + ": the arrival is before the departure");
            }
            if (r.fromStationId() != null && r.fromStationId().equals(r.toStationId())) {
                throw ApiException.badRequest("Leg " + n + ": from and to are the same station");
            }
            PackageLeg l = new PackageLeg();
            l.setFromStationId(station(r.fromStationId(), brand));
            l.setToStationId(station(r.toStationId(), brand));
            l.setTransferMode(r.transferMode());
            l.setUnitKind(blank(r.unitKind()) == null ? null : config.require(ConfigList.UNIT_KIND, r.unitKind(), brand).getCode());
            l.setCarrierId(r.carrierId() == null ? null : pricing.carrier(r.carrierId(), brand).getId());
            l.setPlannedDeparture(r.plannedDeparture());
            l.setPlannedArrival(r.plannedArrival());
            l.setNotes(blank(r.notes()));
            out.add(l);
        }
        return out;
    }

    private Partner partner(UUID id, UUID brand, PartnerType type, String what) {
        Partner p = partners.findById(id).orElseThrow(() -> ApiException.badRequest("The " + what + " was not found"));
        brands.same(brand, p.getBrandId(), "The " + what);
        if (p.getType() != type) {
            throw ApiException.badRequest(p.getName() + " is not a " + type.name().toLowerCase() + " (the " + what + " must be one)");
        }
        return p;
    }

    private UUID station(UUID id, UUID brand) {
        if (id == null) {
            return null;
        }
        Station s = stations.findById(id).orElseThrow(() -> ApiException.badRequest("Station not found"));
        brands.same(brand, s.getBrandId(), "The station");
        return s.getId();
    }

    /** A line in a package's history from another module (bundles, bookings). */
    @Transactional
    public void note(CargoPackage p, String action, String summary) {
        record(p, action, summary);
    }

    private void record(CargoPackage p, String action, String summary) {
        PackageHistory h = new PackageHistory();
        h.setBrandId(p.getBrandId());
        h.setPackageId(p.getId());
        h.setAction(action);
        h.setSummary(summary.length() > 1000 ? summary.substring(0, 997) + "..." : summary);
        h.setChargeMethod(p.getChargeMethod());
        h.setPricingRuleName(p.getPricingRuleName());
        h.setTotalCharge(p.getTotalCharge());
        h.setCurrency(p.getCurrency());
        h.setUsername(CurrentUser.get().username());
        h.setOccurredAt(Instant.now());
        history.save(h);
    }

    /** The fields whose changes the history names, as text. */
    private Map<String, String> snapshot(CargoPackage p, List<PackageLeg> route, Brand b) {
        ZoneId z = zone(b);
        Map<UUID, Station> st = stationsOf(Stream.concat(Stream.of(p.getStartStationId(), p.getDestinationStationId()),
                route.stream().flatMap(l -> Stream.of(l.getFromStationId(), l.getToStationId()))).toList());
        Map<UUID, String> names = partnerNames(Stream.of(p.getSupplierId(), p.getCustomerId()).filter(Objects::nonNull).toList());
        Map<String, String> m = new LinkedHashMap<>();
        m.put("Product", p.getProductCode());
        m.put("Description", p.getDescription());
        m.put("Quantity", plain(p.getQuantity()));
        m.put("Supplier", names.get(p.getSupplierId()));
        m.put("Customer", names.get(p.getCustomerId()));
        m.put("Product owner", p.getProductOwner());
        m.put("Consignor", join(p.getConsignorName(), p.getConsignorAddress(), p.getConsignorIdNo()));
        m.put("Consignee", join(p.getConsigneeName(), p.getConsigneePhone(), p.getConsigneeAddress()));
        m.put("From / to", join(p.getOrigin(), p.getDestination()));
        m.put("Modes", p.getTransferModes());
        m.put("Priority", p.getPriority().name());
        m.put("Stations", join(code(st.get(p.getStartStationId())), code(st.get(p.getDestinationStationId()))));
        m.put("Pickup", when(p.getPickupAt(), z));
        m.put("Expected delivery", when(p.getExpectedDeliveryAt(), z));
        m.put("Route", route.isEmpty() ? null : route.stream().map(l -> dash(code(st.get(l.getFromStationId()))) + ">" + dash(code(st.get(l.getToStationId())))
                + " " + l.getTransferMode() + (l.getPlannedDeparture() == null ? "" : " " + when(l.getPlannedDeparture(), z))).collect(Collectors.joining(", ")));
        m.put("Weight kg", plain(p.getWeightKg()));
        m.put("Volume m3", plain(p.getVolumeCbm()));
        m.put("Pricing", p.getChargeMethod().name() + (p.getPricingMode() == null ? "" : " " + p.getPricingMode()));
        m.put("Rate card", p.getPricingRuleName());
        m.put("Charge", chargeText(p));
        return m;
    }

    private PackageDetail detail(CargoPackage p) {
        Brand b = brands.brand(p.getBrandId());
        List<PackageLeg> route = legs.findByPackageIdOrderBySeqAsc(p.getId());
        Map<UUID, Station> st = stationsOf(Stream.concat(Stream.of(p.getStartStationId(), p.getDestinationStationId()),
                route.stream().flatMap(l -> Stream.of(l.getFromStationId(), l.getToStationId()))).toList());
        Map<UUID, String> names = partnerNames(Stream.concat(Stream.of(p.getSupplierId(), p.getCustomerId(), p.getCarrierId()),
                route.stream().map(PackageLeg::getCarrierId)).toList());
        Product product = p.getProductId() == null ? null : products.findById(p.getProductId()).orElse(null);
        ConfigItem kind = product == null || product.getCargoKind() == null ? null
                : config.byCode(ConfigList.CARGO_KIND).get(product.getCargoKind().toUpperCase(Locale.ROOT));
        List<LegDto> legDtos = route.stream().map(l -> new LegDto(l.getId(), l.getSeq(), ref(st.get(l.getFromStationId())),
                ref(st.get(l.getToStationId())), l.getTransferMode(), l.getUnitKind(), l.getCarrierId(), names.get(l.getCarrierId()),
                l.getPlannedDeparture(), l.getPlannedArrival(), l.getNotes())).toList();
        List<HistoryDto> hist = history.findByPackageIdOrderByOccurredAtDesc(p.getId()).stream().map(h -> new HistoryDto(h.getId(),
                h.getAction(), h.getSummary(), h.getChargeMethod(), h.getPricingRuleName(), h.getTotalCharge(), h.getCurrency(),
                h.getUsername(), h.getOccurredAt())).toList();
        return new PackageDetail(p.getId(), p.getBrandId(), b.getCode(), b.getName(), p.getPackageCode(), p.getStatus(),
                p.getProductId(), p.getProductCode(), product == null ? null : product.getName(), product == null ? null : product.getCargoKind(),
                kind == null ? null : kind.getName(), kind == null ? List.of() : List.copyOf(kind.flagSet()),
                p.getDescription(), p.getQuantity(),
                p.getSupplierId(), names.get(p.getSupplierId()), p.getCustomerId(), names.get(p.getCustomerId()), p.getProductOwner(),
                p.getConsignorName(), p.getConsignorAddress(), p.getConsignorIdNo(),
                p.getConsigneeName(), p.getConsigneePhone(), p.getConsigneeAddress(),
                p.getOrigin(), p.getDestination(), List.copyOf(p.modes()), p.getPriority(),
                ref(st.get(p.getStartStationId())), ref(st.get(p.getDestinationStationId())), p.getPickupAt(), p.getExpectedDeliveryAt(), legDtos,
                p.getWeightKg(), p.getVolumeCbm(), p.getChargeMethod(), p.getPricingRuleId(), p.getPricingRuleName(),
                p.getPricingMode(), p.getUnitKind(), p.getCarrierId(), names.get(p.getCarrierId()),
                p.getWeightCharge(), p.getVolumeCharge(), p.getPackingCharge(), p.getLabourCharge(), p.getTransportCharge(),
                p.isMinChargeApplied(), p.getTotalCharge(), p.getCurrency(), p.getBundleId(), p.getBookingId(), p.getNotes(),
                hist, bundleService.bundlesOf(p.getId()), p.getCreatedAt(), p.getCreatedBy(), p.getUpdatedAt(), p.getUpdatedBy(),
                p.getStatus().editable());
    }

    private CargoPackage load(UUID id) {
        return mine(packages.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Package", id)));
    }

    /** Customers only reach their own packages. */
    private static CargoPackage mine(CargoPackage p) {
        CurrentUser me = CurrentUser.get();
        if (me.role() == Role.CUSTOMER && (me.partnerId() == null || !me.partnerId().equals(p.getCustomerId()))) {
            throw new ResourceNotFoundException("Package not found");
        }
        return p;
    }

    private Map<UUID, Station> stationsOf(Collection<UUID> ids) {
        List<UUID> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        return wanted.isEmpty() ? new java.util.HashMap<>() : stations.findAllById(wanted).stream().collect(Collectors.toMap(Station::getId, s -> s, (a, c) -> a));
    }

    private Map<UUID, String> partnerNames(Collection<UUID> ids) {
        List<UUID> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        return wanted.isEmpty() ? new java.util.HashMap<>() : partners.findAllById(wanted).stream().collect(Collectors.toMap(Partner::getId, Partner::getName, (a, c) -> a));
    }

    private static StationRef ref(Station s) {
        return s == null ? null : new StationRef(s.getId(), s.getCode(), s.getName(), s.getLatitude(), s.getLongitude());
    }

    private static String code(Station s) {
        return s == null ? null : s.getCode();
    }

    private static ZoneId zone(Brand b) {
        try {
            return ZoneId.of(b.getTimeZone() == null ? "Asia/Kolkata" : b.getTimeZone());
        } catch (RuntimeException e) {
            return ZoneId.of("Asia/Kolkata");
        }
    }

    private static String chargeText(CargoPackage p) {
        DecimalFormat f = new DecimalFormat("#,##0.00");
        return f.format(p.getTotalCharge()) + " " + p.getCurrency();
    }

    private static String when(Instant i, ZoneId z) {
        return i == null ? null : WHEN.format(i.atZone(z));
    }

    private static String plain(BigDecimal b) {
        return b == null ? null : b.stripTrailingZeros().toPlainString();
    }

    private static String join(String... parts) {
        String s = Stream.of(parts).filter(Objects::nonNull).collect(Collectors.joining(" / "));
        return s.isEmpty() ? null : s;
    }

    private static String dash(String s) {
        return s == null ? "—" : s;
    }

    private static BigDecimal money(BigDecimal b) {
        return (b == null ? BigDecimal.ZERO : b).setScale(2, RoundingMode.HALF_UP);
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String upper(String s) {
        return blank(s) == null ? null : s.trim().toUpperCase(Locale.ROOT);
    }
}
