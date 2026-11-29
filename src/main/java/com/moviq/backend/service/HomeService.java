/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.HomeDtos.BrandCard;
import com.moviq.backend.dto.HomeDtos.BrandFigures;
import com.moviq.backend.dto.HomeDtos.Home;
import com.moviq.backend.entity.Brand;
import com.moviq.backend.entity.Crew;
import com.moviq.backend.entity.Fleet;
import com.moviq.backend.entity.InventoryItem;
import com.moviq.backend.entity.Partner;
import com.moviq.backend.entity.PartnerType;
import com.moviq.backend.repository.BrandRepository;
import com.moviq.backend.repository.CrewRepository;
import com.moviq.backend.repository.FleetRepository;
import com.moviq.backend.repository.InventoryItemRepository;
import com.moviq.backend.repository.PartnerRepository;
import com.moviq.backend.repository.PricingRuleRepository;
import com.moviq.backend.repository.ProductRepository;
import com.moviq.backend.repository.StationRepository;
import com.moviq.backend.repository.WarehouseRepository;
import com.moviq.backend.security.BrandContext;
import com.moviq.backend.security.CurrentUser;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The home page after sign-in: the brand a person works for (or every brand for owners) with its details, bank account
 * and what it runs: customers, fleet by air / sea / land, crew, stations, warehouses, products and stock.
 */
@Service
@RequiredArgsConstructor
public class HomeService {

    private final BrandAccess access;
    private final BrandRepository brands;
    private final PartnerRepository partners;
    private final FleetRepository fleet;
    private final CrewRepository crew;
    private final StationRepository stations;
    private final WarehouseRepository warehouses;
    private final ProductRepository products;
    private final InventoryItemRepository inventory;
    private final PricingRuleRepository pricing;

    @Transactional(readOnly = true)
    public Home home(CurrentUser me) {
        UUID scope = BrandContext.filterValue();
        List<Brand> mine = access.mine().stream().filter(b -> BrandContext.ALL.equals(scope) || b.getId().equals(scope)).toList();
        // counted once over everything this person sees, then split by brand
        List<Partner> allPartners = partners.findAll();
        List<Fleet> allFleet = fleet.findAll();
        List<Crew> allCrew = crew.findAll();
        List<InventoryItem> allStock = inventory.findAll();
        Map<UUID, Long> stationCount = count(stations.findAll().stream().map(s -> s.getBrandId()).toList());
        Map<UUID, Long> warehouseCount = count(warehouses.findAll().stream().map(w -> w.getBrandId()).toList());
        Map<UUID, Long> productCount = count(products.findAll().stream().map(p -> p.getBrandId()).toList());
        Map<UUID, Long> pricingCount = count(pricing.findAll().stream().map(p -> p.getBrandId()).toList());
        LocalDate soon = LocalDate.now().plusDays(30);
        List<BrandCard> cards = mine.stream().map(b -> {
            UUID id = b.getId();
            Map<String, Long> byClass = new TreeMap<>(allFleet.stream().filter(f -> f.getBrandId().equals(id))
                    .collect(Collectors.groupingBy(f -> f.getTransportClass().name(), Collectors.counting())));
            BrandFigures figures = new BrandFigures(
                    allPartners.stream().filter(p -> p.getBrandId().equals(id) && p.getType() == PartnerType.CUSTOMER).count(),
                    allPartners.stream().filter(p -> p.getBrandId().equals(id) && p.getType() != PartnerType.CUSTOMER).count(),
                    allFleet.stream().filter(f -> f.getBrandId().equals(id)).count(),
                    allCrew.stream().filter(c -> c.getBrandId().equals(id)).count(),
                    stationCount.getOrDefault(id, 0L), warehouseCount.getOrDefault(id, 0L), productCount.getOrDefault(id, 0L),
                    allStock.stream().filter(i -> i.getBrandId().equals(id)).count(),
                    allStock.stream().filter(i -> i.getBrandId().equals(id) && i.getReorderLevel() != null
                            && i.getQuantity().compareTo(i.getReorderLevel()) < 0).count(),
                    pricingCount.getOrDefault(id, 0L), byClass,
                    allCrew.stream().filter(c -> c.getBrandId().equals(id) && c.getLicenseExpiry() != null && c.getLicenseExpiry().isBefore(soon)).count());
            return new BrandCard(id, b.getCode(), b.getName(), b.getCategory(), b.getTagline(), b.getAbout(), b.getAddress(),
                    b.getContactNumber(), b.getEmail(), b.getWebsite(), b.getGstNumber(), b.getOwners(), b.getLaunchedDate(), b.getCurrency(),
                    b.getColorPalette(), b.getBankName(), mask(b.getAccountNumber()), b.getIfsc(), b.getUpiId(), figures);
        }).toList();
        return new Home(me.fullName(), me.role().name(), me.allBrands(), cards);
    }

    private static Map<UUID, Long> count(List<UUID> ids) {
        return ids.stream().collect(Collectors.groupingBy(i -> i, Collectors.counting()));
    }

    /** Only the last four digits on the home page. */
    private static String mask(String number) {
        return number == null ? null : "•••• " + number.substring(Math.max(0, number.length() - 4));
    }
}
