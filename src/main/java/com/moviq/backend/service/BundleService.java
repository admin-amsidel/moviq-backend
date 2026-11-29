/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.BundleDtos.BundleDetail;
import com.moviq.backend.dto.BundleDtos.BundleHistoryDto;
import com.moviq.backend.dto.BundleDtos.BundlePackageRow;
import com.moviq.backend.dto.BundleDtos.BundleRef;
import com.moviq.backend.dto.BundleDtos.BundleRequest;
import com.moviq.backend.dto.BundleDtos.BundleRow;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.entity.Brand;
import com.moviq.backend.entity.Bundle;
import com.moviq.backend.entity.BundleHistory;
import com.moviq.backend.entity.BundlePackage;
import com.moviq.backend.entity.BundleStatus;
import com.moviq.backend.entity.CargoPackage;
import com.moviq.backend.entity.ConfigItem;
import com.moviq.backend.entity.ConfigList;
import com.moviq.backend.entity.PackageStatus;
import com.moviq.backend.entity.Partner;
import com.moviq.backend.entity.PartnerType;
import com.moviq.backend.entity.TransferMode;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.BundleHistoryRepository;
import com.moviq.backend.repository.BundlePackageRepository;
import com.moviq.backend.repository.BundleRepository;
import com.moviq.backend.repository.CargoPackageRepository;
import com.moviq.backend.repository.PartnerRepository;
import com.moviq.backend.security.BrandContext;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.security.Menus;
import com.moviq.backend.util.Specs;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bundle management: packages moved together under one ID and QR code. The totals (count, weight, volume) are always
 * worked out from the packages, again whenever a package changes. A package is in one active bundle at a time, unless
 * the person explicitly allows it and holds the "share packages" permission. Packages are added and removed while the
 * bundle is open; closing seals it for transport. Every change is kept in the bundle's history and the audit log.
 */
@Service
@RequiredArgsConstructor
public class BundleService {

    /** Packages that may go in a bundle. */
    private static final Set<PackageStatus> BUNDLEABLE = Set.of(PackageStatus.REGISTERED, PackageStatus.BUNDLED);

    private final BundleRepository bundles;
    private final BundlePackageRepository contents;
    private final BundleHistoryRepository history;
    private final CargoPackageRepository packages;
    private final PartnerRepository partners;
    private final ConfigService config;
    private final BrandAccess brands;
    private final MenuAccessService menus;
    private final NumberSequenceService numbers;
    private final AuditService audit;

    // ------------------------------------------------------------------ reading

    @Transactional(readOnly = true)
    public PageResponse<BundleRow> list(String q, BundleStatus status, TransferMode mode, Pageable pageable) {
        Specification<Bundle> spec = Specs.<Bundle>textSearch(q, "bundleCode", "description", "notes")
                .and(Specs.eq("status", status)).and(Specs.eq("transferMode", mode));
        Page<Bundle> page = bundles.findAll(spec, pageable);
        Map<UUID, String> names = partnerNames(page.getContent().stream().flatMap(b -> Stream.of(b.getCustomerId(), b.getSupplierId())).toList());
        return PageResponse.of(page, b -> new BundleRow(b.getId(), b.getBrandId(), b.getBundleCode(), b.getStatus(), b.getDescription(),
                names.get(b.getCustomerId()), names.get(b.getSupplierId()), b.getTransferMode(), b.getUnitKind(), b.getPackageCount(),
                b.getTotalWeightKg(), b.getTotalVolumeCbm(), expected(b), b.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public BundleDetail get(UUID id) {
        return detail(load(id));
    }

    /** What a bundle's QR code (its link) or typed ID opens. */
    @Transactional(readOnly = true)
    public BundleDetail byCode(String code) {
        String c = code == null ? "" : code.trim();
        int slash = c.lastIndexOf('/');
        if (slash >= 0) {
            c = c.substring(slash + 1);
        }
        return detail(bundles.findByBundleCodeIgnoreCase(c)
                .orElseThrow(() -> new ResourceNotFoundException("No bundle " + code + " (in the brands you can see)")));
    }

    /** Packages that could go in a bundle: registered or bundled, of its brand, not in it yet; those in other bundles say which. */
    @Transactional(readOnly = true)
    public List<BundlePackageRow> candidates(UUID bundleId, String q) {
        UUID brand;
        Set<UUID> already = Set.of();
        if (bundleId != null) {
            Bundle b = load(bundleId);
            brand = b.getBrandId();
            already = contents.findByBundleIdOrderByCreatedAtAsc(bundleId).stream().map(BundlePackage::getPackageId).collect(Collectors.toSet());
        } else {
            brand = BrandContext.bound().or(BrandContext::picked).orElse(null);
        }
        Specification<CargoPackage> spec = Specs.<CargoPackage>textSearch(q, "packageCode", "productCode", "description", "consigneeName",
                "destination").and((root, query, cb) -> root.get("status").in(BUNDLEABLE));
        if (brand != null) {
            spec = spec.and(Specs.eq("brandId", brand));
        }
        Set<UUID> skip = already;
        List<CargoPackage> found = packages.findAll(spec, PageRequest.of(0, 60, Sort.by(Sort.Direction.DESC, "createdAt"))).getContent()
                .stream().filter(p -> !skip.contains(p.getId())).toList();
        return rows(found, Map.of(), bundleId);
    }

    /** The active bundles a package is in (its page shows them). */
    @Transactional(readOnly = true)
    public List<BundleRef> bundlesOf(UUID packageId) {
        List<UUID> ids = contents.findByPackageId(packageId).stream().map(BundlePackage::getBundleId).toList();
        return bundles.findAllById(ids).stream().sorted((a, c) -> c.getCreatedAt().compareTo(a.getCreatedAt()))
                .map(b -> new BundleRef(b.getId(), b.getBundleCode(), b.getStatus())).toList();
    }

    // ------------------------------------------------------------------ changing

    @Transactional
    public BundleDetail create(BundleRequest req) {
        Bundle b = new Bundle();
        b.setBrandId(brands.brandFor(req.brandId()));
        Brand brand = brands.brand(b.getBrandId());
        apply(b, req);
        b.setBundleCode(numbers.next("BDL", brand.getCode()));
        Bundle saved = bundles.save(b);
        List<String> added = req.packageIds() == null ? List.of() : add(saved, req.packageIds(), req.share());
        recalc(saved);
        String what = "Created" + (saved.getDescription() == null ? "" : " for " + saved.getDescription()) + " with " + saved.getPackageCount()
                + " package(s)" + (added.isEmpty() ? "" : ": " + String.join(", ", added));
        record(saved, "CREATED", what);
        audit.record("BUNDLE_ADDED", "Bundle", saved.getId(), saved.getBundleCode() + ": " + what);
        return detail(saved);
    }

    @Transactional
    public BundleDetail update(UUID id, BundleRequest req) {
        Bundle b = load(id);
        if (b.getStatus() != BundleStatus.OPEN && b.getStatus() != BundleStatus.CLOSED) {
            throw ApiException.badRequest("Bundle " + b.getBundleCode() + " is " + word(b.getStatus()) + "; it can no longer be changed");
        }
        Map<String, String> before = snapshot(b);
        apply(b, req);
        Map<String, String> after = snapshot(b);
        List<String> changes = new ArrayList<>();
        after.forEach((k, v) -> {
            if (!Objects.equals(before.get(k), v)) {
                changes.add(k + ": " + dash(before.get(k)) + " → " + dash(v));
            }
        });
        Bundle saved = bundles.save(b);
        if (!changes.isEmpty()) {
            record(saved, "UPDATED", String.join("; ", changes));
            audit.record("BUNDLE_CHANGED", "Bundle", saved.getId(), saved.getBundleCode() + ": " + String.join("; ", changes));
        }
        if (req.packageIds() != null && !req.packageIds().isEmpty()) {
            Set<UUID> wanted = new LinkedHashSet<>(req.packageIds());
            Set<UUID> now = contents.findByBundleIdOrderByCreatedAtAsc(id).stream().map(BundlePackage::getPackageId)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            List<UUID> toAdd = wanted.stream().filter(p -> !now.contains(p)).toList();
            List<UUID> toRemove = now.stream().filter(p -> !wanted.contains(p)).toList();
            if (!toAdd.isEmpty() || !toRemove.isEmpty()) {
                requireOpen(saved);
                for (UUID p : toRemove) {
                    removeOne(saved, p, "Removed");
                }
                List<String> added = add(saved, toAdd, req.share());
                recalc(saved);
                if (!added.isEmpty()) {
                    record(saved, "ADDED", "Added " + String.join(", ", added));
                }
            }
        }
        return detail(saved);
    }

    @Transactional
    public BundleDetail addPackages(UUID id, List<UUID> packageIds, boolean allowShared) {
        Bundle b = load(id);
        requireOpen(b);
        List<String> added = add(b, packageIds, allowShared);
        recalc(b);
        if (!added.isEmpty()) {
            record(b, "ADDED", "Added " + String.join(", ", added));
            audit.record("BUNDLE_PACKAGES_ADDED", "Bundle", b.getId(), b.getBundleCode() + ": " + String.join(", ", added));
        }
        return detail(b);
    }

    @Transactional
    public BundleDetail removePackage(UUID id, UUID packageId) {
        Bundle b = load(id);
        requireOpen(b);
        removeOne(b, packageId, "Removed");
        recalc(b);
        return detail(b);
    }

    @Transactional
    public BundleDetail close(UUID id) {
        Bundle b = load(id);
        requireOpen(b);
        if (b.getPackageCount() == 0) {
            throw ApiException.badRequest("Add packages before closing the bundle");
        }
        return status(b, BundleStatus.CLOSED, "CLOSED", "Closed (sealed for transport) with " + b.getPackageCount() + " package(s)");
    }

    @Transactional
    public BundleDetail reopen(UUID id) {
        Bundle b = load(id);
        if (b.getStatus() != BundleStatus.CLOSED) {
            throw ApiException.badRequest("Only a closed bundle can be reopened; " + b.getBundleCode() + " is " + word(b.getStatus()));
        }
        return status(b, BundleStatus.OPEN, "REOPENED", "Reopened to change its packages");
    }

    @Transactional
    public BundleDetail cancel(UUID id, String reason) {
        Bundle b = load(id);
        if (b.getStatus() != BundleStatus.OPEN && b.getStatus() != BundleStatus.CLOSED) {
            throw ApiException.badRequest("Bundle " + b.getBundleCode() + " is " + word(b.getStatus()) + "; it cannot be cancelled here");
        }
        b.setStatus(BundleStatus.CANCELLED);
        bundles.save(b);
        // its packages are free again (the bundle keeps its list for the record)
        for (BundlePackage link : contents.findByBundleIdOrderByCreatedAtAsc(id)) {
            packages.findById(link.getPackageId()).ifPresent(p -> release(p, b.getId()));
        }
        String why = blank(reason) == null ? "Cancelled" : "Cancelled: " + reason.trim();
        record(b, "CANCELLED", why + "; its packages are free again");
        audit.record("BUNDLE_CANCELLED", "Bundle", b.getId(), b.getBundleCode() + ": " + why);
        return detail(b);
    }

    /** A package changed: its active bundles' totals follow, and their history says why when they moved. */
    @Transactional
    public void packageChanged(CargoPackage p, String what) {
        for (Bundle b : activeBundlesOf(p.getId(), null)) {
            BigDecimal w = b.getTotalWeightKg();
            BigDecimal v = b.getTotalVolumeCbm();
            recalc(b);
            if (w.compareTo(b.getTotalWeightKg()) != 0 || v.compareTo(b.getTotalVolumeCbm()) != 0) {
                record(b, "PACKAGE_CHANGED", p.getPackageCode() + " changed (" + what + "); totals now " + plain(b.getTotalWeightKg()) + " kg, "
                        + plain(b.getTotalVolumeCbm()) + " m³");
            }
        }
    }

    /** A package was cancelled: it leaves every active bundle. */
    @Transactional
    public void packageCancelled(CargoPackage p) {
        for (Bundle b : activeBundlesOf(p.getId(), null)) {
            contents.findByBundleIdAndPackageId(b.getId(), p.getId()).ifPresent(contents::delete);
            contents.flush();
            recalc(b);
            record(b, "REMOVED", "Removed " + p.getPackageCode() + " (the package was cancelled)");
        }
    }

    // ------------------------------------------------------------------ rules

    private void apply(Bundle b, BundleRequest req) {
        UUID brand = b.getBrandId();
        b.setDescription(blank(req.description()));
        b.setCustomerId(req.customerId() == null ? null : partner(req.customerId(), brand, PartnerType.CUSTOMER, "customer").getId());
        b.setSupplierId(req.supplierId() == null ? null : partner(req.supplierId(), brand, PartnerType.VENDOR, "supplier").getId());
        b.setTransferMode(req.transferMode());
        b.setUnitKind(blank(req.unitKind()) == null ? null : config.require(ConfigList.UNIT_KIND, req.unitKind(), brand).getCode());
        b.setExpectedVolumeCbm(req.expectedVolumeCbm() == null ? BigDecimal.ZERO : req.expectedVolumeCbm());
        b.setNotes(blank(req.remarks()));
    }

    /** Puts packages in the bundle; returns their codes. */
    private List<String> add(Bundle b, Collection<UUID> ids, boolean allowShared) {
        List<String> added = new ArrayList<>();
        CurrentUser me = CurrentUser.get();
        for (UUID id : new LinkedHashSet<>(ids)) {
            CargoPackage p = packages.findById(id).orElseThrow(() -> ApiException.badRequest("Package not found"));
            brands.same(b.getBrandId(), p.getBrandId(), "Package " + p.getPackageCode());
            if (!BUNDLEABLE.contains(p.getStatus())) {
                throw ApiException.badRequest("Package " + p.getPackageCode() + " is " + p.getStatus().name().toLowerCase().replace('_', ' ')
                        + "; only registered packages go in a bundle");
            }
            if (contents.findByBundleIdAndPackageId(b.getId(), id).isPresent()) {
                continue;
            }
            List<Bundle> others = activeBundlesOf(id, b.getId());
            if (!others.isEmpty()) {
                String where = others.stream().map(Bundle::getBundleCode).collect(Collectors.joining(", "));
                if (!allowShared) {
                    throw ApiException.conflict("Package " + p.getPackageCode() + " is already in active bundle " + where
                            + ". Remove it there, or allow it in several bundles (needs the \"Share packages between bundles\" permission).");
                }
                if (!menus.can(me, Menus.BUNDLE_SHARE)) {
                    throw ApiException.forbidden("Package " + p.getPackageCode() + " is in bundle " + where
                            + "; putting it in another bundle too needs the \"Share packages between bundles\" permission. Ask your admin.");
                }
            }
            BundlePackage link = new BundlePackage();
            link.setBrandId(b.getBrandId());
            link.setBundleId(b.getId());
            link.setPackageId(id);
            link.setShared(!others.isEmpty());
            contents.save(link);
            p.setBundleId(b.getId());
            if (p.getStatus() == PackageStatus.REGISTERED) {
                p.setStatus(PackageStatus.BUNDLED);
            }
            packages.save(p);
            added.add(p.getPackageCode() + (others.isEmpty() ? "" : " (also in " + others.stream().map(Bundle::getBundleCode).collect(Collectors.joining(", ")) + ")"));
        }
        contents.flush();
        return added;
    }

    private void removeOne(Bundle b, UUID packageId, String verb) {
        BundlePackage link = contents.findByBundleIdAndPackageId(b.getId(), packageId)
                .orElseThrow(() -> ApiException.badRequest("That package is not in bundle " + b.getBundleCode()));
        contents.delete(link);
        contents.flush();
        CargoPackage p = packages.findById(packageId).orElse(null);
        if (p != null) {
            release(p, b.getId());
        }
        String code = p == null ? packageId.toString() : p.getPackageCode();
        record(b, "REMOVED", verb + " " + code);
        audit.record("BUNDLE_PACKAGE_REMOVED", "Bundle", b.getId(), b.getBundleCode() + ": " + verb + " " + code);
    }

    /** A package leaves a bundle: it points at another active bundle it is in, or is free (registered) again. */
    private void release(CargoPackage p, UUID bundleId) {
        List<Bundle> others = activeBundlesOf(p.getId(), bundleId);
        if (Objects.equals(p.getBundleId(), bundleId)) {
            p.setBundleId(others.isEmpty() ? null : others.getFirst().getId());
        }
        if (others.isEmpty() && p.getStatus() == PackageStatus.BUNDLED) {
            p.setStatus(PackageStatus.REGISTERED);
        }
        packages.save(p);
    }

    /** Count, weight and volume from the packages as they are now. */
    private void recalc(Bundle b) {
        List<UUID> ids = contents.findByBundleIdOrderByCreatedAtAsc(b.getId()).stream().map(BundlePackage::getPackageId).toList();
        List<CargoPackage> ps = packages.findAllById(ids);
        b.setPackageCount(ps.size());
        b.setTotalWeightKg(ps.stream().map(CargoPackage::getWeightKg).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add));
        b.setTotalVolumeCbm(ps.stream().map(CargoPackage::getVolumeCbm).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add));
        bundles.save(b);
    }

    private BundleDetail status(Bundle b, BundleStatus to, String action, String what) {
        b.setStatus(to);
        bundles.save(b);
        record(b, action, what);
        audit.record("BUNDLE_" + action, "Bundle", b.getId(), b.getBundleCode() + ": " + what);
        return detail(b);
    }

    private static void requireOpen(Bundle b) {
        if (b.getStatus() != BundleStatus.OPEN) {
            throw ApiException.badRequest("Bundle " + b.getBundleCode() + " is " + word(b.getStatus())
                    + (b.getStatus() == BundleStatus.CLOSED ? "; reopen it to add or remove packages" : "; its packages can no longer change"));
        }
    }

    private List<Bundle> activeBundlesOf(UUID packageId, UUID except) {
        List<UUID> ids = contents.findByPackageId(packageId).stream().map(BundlePackage::getBundleId).filter(i -> !i.equals(except)).toList();
        return ids.isEmpty() ? List.of() : bundles.findAllById(ids).stream().filter(x -> x.getStatus().active()).toList();
    }

    private Partner partner(UUID id, UUID brand, PartnerType type, String what) {
        Partner p = partners.findById(id).orElseThrow(() -> ApiException.badRequest("The " + what + " was not found"));
        brands.same(brand, p.getBrandId(), "The " + what);
        if (p.getType() != type) {
            throw ApiException.badRequest(p.getName() + " is not a " + type.name().toLowerCase() + " (the " + what + " must be one)");
        }
        return p;
    }

    /** A line in a bundle's history from another module (bookings). */
    @Transactional
    public void note(Bundle b, String action, String summary) {
        record(b, action, summary);
    }

    private void record(Bundle b, String action, String summary) {
        BundleHistory h = new BundleHistory();
        h.setBrandId(b.getBrandId());
        h.setBundleId(b.getId());
        h.setAction(action);
        h.setSummary(summary.length() > 1000 ? summary.substring(0, 997) + "..." : summary);
        h.setPackageCount(b.getPackageCount());
        h.setTotalWeightKg(b.getTotalWeightKg());
        h.setUsername(CurrentUser.get().username());
        h.setOccurredAt(Instant.now());
        history.save(h);
    }

    // ------------------------------------------------------------------ views

    private BundleDetail detail(Bundle b) {
        Brand brand = brands.brand(b.getBrandId());
        List<BundlePackage> links = contents.findByBundleIdOrderByCreatedAtAsc(b.getId());
        Map<UUID, BundlePackage> byPackage = links.stream().collect(Collectors.toMap(BundlePackage::getPackageId, Function.identity(), (x, y) -> x, LinkedHashMap::new));
        Map<UUID, CargoPackage> ps = packages.findAllById(byPackage.keySet()).stream().collect(Collectors.toMap(CargoPackage::getId, Function.identity()));
        List<CargoPackage> ordered = byPackage.keySet().stream().map(ps::get).filter(Objects::nonNull).toList();
        Map<UUID, String> names = partnerNames(Stream.of(b.getCustomerId(), b.getSupplierId()).toList());
        ConfigItem kind = b.getUnitKind() == null ? null : config.byCode(ConfigList.UNIT_KIND).get(b.getUnitKind().toUpperCase(Locale.ROOT));
        List<BundleHistoryDto> hist = history.findByBundleIdOrderByOccurredAtDesc(b.getId()).stream().map(h -> new BundleHistoryDto(h.getId(),
                h.getAction(), h.getSummary(), h.getPackageCount(), h.getTotalWeightKg(), h.getUsername(), h.getOccurredAt())).toList();
        return new BundleDetail(b.getId(), b.getBrandId(), brand.getCode(), brand.getName(), b.getBundleCode(), b.getStatus(), b.getDescription(),
                b.getCustomerId(), names.get(b.getCustomerId()), b.getSupplierId(), names.get(b.getSupplierId()), b.getTransferMode(),
                b.getUnitKind(), kind == null ? null : kind.getName(), b.getPackageCount(), b.getTotalWeightKg(), b.getTotalVolumeCbm(),
                expected(b), b.getExpectedVolumeCbm().signum() == 0, b.getNotes(), b.getBookingId(), rows(ordered, byPackage, b.getId()), hist,
                b.getCreatedAt(), b.getCreatedBy(), b.getUpdatedAt(), b.getUpdatedBy(), b.getStatus() == BundleStatus.OPEN,
                b.getStatus() == BundleStatus.OPEN || b.getStatus() == BundleStatus.CLOSED);
    }

    private List<BundlePackageRow> rows(List<CargoPackage> ps, Map<UUID, BundlePackage> links, UUID thisBundle) {
        List<UUID> ids = ps.stream().map(CargoPackage::getId).toList();
        Map<UUID, List<UUID>> bundlesByPackage = ids.isEmpty() ? Map.of() : contents.findByPackageIdIn(ids).stream()
                .filter(l -> !l.getBundleId().equals(thisBundle))
                .collect(Collectors.groupingBy(BundlePackage::getPackageId, Collectors.mapping(BundlePackage::getBundleId, Collectors.toList())));
        Map<UUID, Bundle> other = bundles.findAllById(bundlesByPackage.values().stream().flatMap(List::stream).distinct().toList()).stream()
                .filter(x -> x.getStatus().active()).collect(Collectors.toMap(Bundle::getId, Function.identity()));
        Map<UUID, String> names = partnerNames(ps.stream().map(CargoPackage::getCustomerId).toList());
        return ps.stream().map(p -> {
            BundlePackage link = links.get(p.getId());
            List<String> in = bundlesByPackage.getOrDefault(p.getId(), List.of()).stream().map(other::get).filter(Objects::nonNull)
                    .map(Bundle::getBundleCode).toList();
            return new BundlePackageRow(p.getId(), p.getPackageCode(), p.getProductCode(), p.getDescription(), p.getWeightKg(), p.getVolumeCbm(),
                    p.getStatus(), names.get(p.getCustomerId()), p.getConsigneeName(), p.getDestination(), link != null && link.isShared(),
                    link == null ? null : link.getCreatedAt(), link == null ? null : link.getCreatedBy(), in);
        }).toList();
    }

    private Map<String, String> snapshot(Bundle b) {
        Map<UUID, String> names = partnerNames(Stream.of(b.getCustomerId(), b.getSupplierId()).toList());
        Map<String, String> m = new LinkedHashMap<>();
        m.put("Description", b.getDescription());
        m.put("Customer", names.get(b.getCustomerId()));
        m.put("Supplier", names.get(b.getSupplierId()));
        m.put("Transportation", b.getTransferMode() == null ? null : b.getTransferMode().name());
        m.put("Vehicle type", b.getUnitKind());
        m.put("Expected volume m3", b.getExpectedVolumeCbm().signum() == 0 ? "the packages' total" : plain(b.getExpectedVolumeCbm()));
        m.put("Remarks", b.getNotes());
        return m;
    }

    private Bundle load(UUID id) {
        return bundles.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Bundle", id));
    }

    private Map<UUID, String> partnerNames(Collection<UUID> ids) {
        List<UUID> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        Map<UUID, String> out = new HashMap<>();
        if (!wanted.isEmpty()) {
            partners.findAllById(wanted).forEach(p -> out.put(p.getId(), p.getName()));
        }
        return out;
    }

    private static BigDecimal expected(Bundle b) {
        return b.getExpectedVolumeCbm().signum() == 0 ? b.getTotalVolumeCbm() : b.getExpectedVolumeCbm();
    }

    private static String word(BundleStatus s) {
        return s.name().toLowerCase().replace('_', ' ');
    }

    private static String plain(BigDecimal b) {
        return b == null ? null : b.stripTrailingZeros().toPlainString();
    }

    private static String dash(String s) {
        return s == null ? "—" : s;
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
