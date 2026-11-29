/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.moviq.backend.dto.BundleDtos.BundleDetail;
import com.moviq.backend.dto.BundleDtos.BundleRequest;
import com.moviq.backend.entity.Brand;
import com.moviq.backend.entity.Bundle;
import com.moviq.backend.entity.BundlePackage;
import com.moviq.backend.entity.BundleStatus;
import com.moviq.backend.entity.CargoPackage;
import com.moviq.backend.entity.PackageStatus;
import com.moviq.backend.entity.TransferMode;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.repository.BundleHistoryRepository;
import com.moviq.backend.repository.BundlePackageRepository;
import com.moviq.backend.repository.BundleRepository;
import com.moviq.backend.repository.CargoPackageRepository;
import com.moviq.backend.repository.PartnerRepository;
import com.moviq.backend.security.CurrentUser;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Bundle rules: totals from the packages, one active bundle per package unless permitted, open bundles only change. */
class BundleServiceTest {

    private static final UUID BRAND = UUID.randomUUID();

    private final Map<UUID, Bundle> bundleStore = new HashMap<>();
    private final Map<UUID, CargoPackage> packageStore = new HashMap<>();
    private final List<BundlePackage> links = new ArrayList<>();
    private final AtomicBoolean mayShare = new AtomicBoolean(false);
    private final AtomicInteger seq = new AtomicInteger();
    private BundleService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(UUID.randomUUID().toString()).claim("username", "ops")
                .claim("name", "Ops").claim("cid", UUID.randomUUID().toString()).claim("role", "EMPLOYEE").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

        BundleRepository bundles = mock(BundleRepository.class);
        when(bundles.save(any())).thenAnswer(i -> {
            Bundle b = i.getArgument(0);
            if (b.getId() == null) {
                b.setId(UUID.randomUUID());
                b.setCreatedAt(Instant.now());
            }
            bundleStore.put(b.getId(), b);
            return b;
        });
        when(bundles.findById(any())).thenAnswer(i -> Optional.ofNullable(bundleStore.get(i.<UUID>getArgument(0))));
        when(bundles.findAllById(any())).thenAnswer(i -> ((Collection<UUID>) i.getArgument(0)).stream().map(bundleStore::get).filter(x -> x != null).toList());

        BundlePackageRepository contents = mock(BundlePackageRepository.class);
        when(contents.save(any())).thenAnswer(i -> {
            BundlePackage l = i.getArgument(0);
            l.setId(UUID.randomUUID());
            l.setCreatedAt(Instant.now().plusMillis(seq.incrementAndGet()));
            links.add(l);
            return l;
        });
        when(contents.findByBundleIdOrderByCreatedAtAsc(any())).thenAnswer(i -> links.stream().filter(l -> l.getBundleId().equals(i.getArgument(0))).toList());
        when(contents.findByPackageId(any())).thenAnswer(i -> links.stream().filter(l -> l.getPackageId().equals(i.getArgument(0))).toList());
        when(contents.findByPackageIdIn(any())).thenAnswer(i -> links.stream().filter(l -> ((Collection<UUID>) i.getArgument(0)).contains(l.getPackageId())).toList());
        when(contents.findByBundleIdAndPackageId(any(), any())).thenAnswer(i -> links.stream()
                .filter(l -> l.getBundleId().equals(i.getArgument(0)) && l.getPackageId().equals(i.getArgument(1))).findFirst());
        org.mockito.Mockito.doAnswer(i -> links.remove(i.<BundlePackage>getArgument(0))).when(contents).delete(any());

        CargoPackageRepository packages = mock(CargoPackageRepository.class);
        when(packages.findById(any())).thenAnswer(i -> Optional.ofNullable(packageStore.get(i.<UUID>getArgument(0))));
        when(packages.findAllById(any())).thenAnswer(i -> ((Collection<UUID>) i.getArgument(0)).stream().map(packageStore::get).filter(x -> x != null).toList());
        when(packages.save(any())).thenAnswer(i -> i.getArgument(0));

        BrandAccess brands = mock(BrandAccess.class);
        when(brands.brandFor(any())).thenReturn(BRAND);
        Brand brand = new Brand();
        brand.setCode("MAIN");
        brand.setName("Main");
        when(brands.brand(any())).thenReturn(brand);
        NumberSequenceService numbers = mock(NumberSequenceService.class);
        when(numbers.next(anyString(), anyString())).thenAnswer(i -> "BDL-MAIN-2026-" + String.format("%06d", seq.incrementAndGet()));
        MenuAccessService menus = mock(MenuAccessService.class);
        when(menus.can(any(CurrentUser.class), any(String[].class))).thenAnswer(i -> mayShare.get());

        service = new BundleService(bundles, contents, mock(BundleHistoryRepository.class), packages, mock(PartnerRepository.class),
                mock(ConfigService.class), brands, menus, numbers, mock(AuditService.class));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void totalsAreWorkedOutFromThePackages() {
        CargoPackage a = pkg("1000", "2");
        CargoPackage b = pkg("250.5", null);
        BundleDetail d = service.create(request(List.of(a.getId(), b.getId()), false));
        assertThat(d.packageCount()).isEqualTo(2);
        assertThat(d.totalWeightKg()).isEqualByComparingTo("1250.5");
        assertThat(d.totalVolumeCbm()).isEqualByComparingTo("2");
        assertThat(d.expectedVolumeCbm()).isEqualByComparingTo("2");
        assertThat(d.expectedVolumeAuto()).isTrue();
        assertThat(a.getStatus()).isEqualTo(PackageStatus.BUNDLED);
    }

    @Test
    void aPackageChangeIsReflectedInItsBundle() {
        CargoPackage a = pkg("1000", "2");
        BundleDetail d = service.create(request(List.of(a.getId()), false));
        a.setWeightKg(new BigDecimal("600"));
        service.packageChanged(a, "Weight kg: 1000 → 600");
        assertThat(service.get(d.id()).totalWeightKg()).isEqualByComparingTo("600");
    }

    @Test
    void aPackageIsInOneActiveBundleUnlessPermitted() {
        CargoPackage a = pkg("10", "0.1");
        service.create(request(List.of(a.getId()), false));
        assertThatThrownBy(() -> service.create(request(List.of(a.getId()), false)))
                .isInstanceOf(ApiException.class).hasMessageContaining("already in active bundle");
        // asked for, but without the permission
        assertThatThrownBy(() -> service.create(request(List.of(a.getId()), true)))
                .isInstanceOf(ApiException.class).hasMessageContaining("permission");
        mayShare.set(true);
        BundleDetail second = service.create(request(List.of(a.getId()), true));
        assertThat(second.packages().getFirst().shared()).isTrue();
        assertThat(second.packages().getFirst().otherBundles()).hasSize(1);
    }

    @Test
    void aCancelledBundleFreesItsPackages() {
        CargoPackage a = pkg("10", "0.1");
        BundleDetail first = service.create(request(List.of(a.getId()), false));
        service.cancel(first.id(), "wrong customer");
        assertThat(a.getStatus()).isEqualTo(PackageStatus.REGISTERED);
        assertThat(a.getBundleId()).isNull();
        // and may go in a new bundle
        assertThat(service.create(request(List.of(a.getId()), false)).packageCount()).isEqualTo(1);
    }

    @Test
    void onlyOpenBundlesChangeTheirPackages() {
        CargoPackage a = pkg("10", "0.1");
        CargoPackage b = pkg("20", "0.2");
        BundleDetail d = service.create(request(List.of(a.getId()), false));
        assertThat(service.close(d.id()).status()).isEqualTo(BundleStatus.CLOSED);
        assertThatThrownBy(() -> service.addPackages(d.id(), List.of(b.getId()), false))
                .isInstanceOf(ApiException.class).hasMessageContaining("reopen");
        service.reopen(d.id());
        assertThat(service.addPackages(d.id(), List.of(b.getId()), false).packageCount()).isEqualTo(2);
        BundleDetail after = service.removePackage(d.id(), a.getId());
        assertThat(after.packageCount()).isEqualTo(1);
        assertThat(after.totalWeightKg()).isEqualByComparingTo("20");
        assertThat(a.getStatus()).isEqualTo(PackageStatus.REGISTERED);
    }

    @Test
    void cancelledOrBookedPackagesCannotBeBundled() {
        CargoPackage a = pkg("10", null);
        a.setStatus(PackageStatus.CANCELLED);
        assertThatThrownBy(() -> service.create(request(List.of(a.getId()), false)))
                .isInstanceOf(ApiException.class).hasMessageContaining("only registered packages");
    }

    private CargoPackage pkg(String kg, String cbm) {
        CargoPackage p = new CargoPackage();
        p.setId(UUID.randomUUID());
        p.setBrandId(BRAND);
        p.setPackageCode("PKG-MAIN-2026-" + String.format("%06d", seq.incrementAndGet()));
        p.setWeightKg(new BigDecimal(kg));
        p.setVolumeCbm(cbm == null ? null : new BigDecimal(cbm));
        packageStore.put(p.getId(), p);
        return p;
    }

    private static BundleRequest request(List<UUID> ids, boolean share) {
        return new BundleRequest(BRAND, "Gulf consolidation", null, null, TransferMode.SEA, null, null, "test", ids, share);
    }
}
