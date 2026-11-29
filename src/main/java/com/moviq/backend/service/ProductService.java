/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.Option;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.WarehouseDtos.ProductDto;
import com.moviq.backend.dto.WarehouseDtos.ProductRequest;
import com.moviq.backend.entity.ConfigItem;
import com.moviq.backend.entity.ConfigList;
import com.moviq.backend.entity.Product;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.ProductRepository;
import com.moviq.backend.util.Specs;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A brand's products, each with its manufacturer and kind of cargo (which carries the hazards). */
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository products;
    private final ConfigService config;
    private final BrandAccess brands;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<ProductDto> list(String q, String cargoKind, Boolean active, Pageable pageable) {
        Map<String, ConfigItem> kinds = config.byCode(ConfigList.CARGO_KIND);
        return PageResponse.of(products.findAll(Specs.<Product>textSearch(q, "code", "name", "manufacturer")
                .and(Specs.eq("cargoKind", cargoKind)).and(Specs.eq("active", active)), pageable), p -> toDto(p, kinds));
    }

    @Transactional(readOnly = true)
    public List<Option> options() {
        return products.findByActiveTrueOrderByNameAsc().stream().map(p -> new Option(p.getId(), p.getCode(), p.getName())).toList();
    }

    @Transactional(readOnly = true)
    public ProductDto get(UUID id) {
        return toDto(load(id), config.byCode(ConfigList.CARGO_KIND));
    }

    @Transactional
    public ProductDto save(UUID id, ProductRequest req) {
        Product p = id == null ? new Product() : load(id);
        if (id == null) {
            p.setBrandId(brands.brandFor(req.brandId()));
        }
        String code = req.code().trim().toUpperCase(Locale.ROOT);
        if ((id == null || !code.equalsIgnoreCase(p.getCode())) && products.existsByCodeIgnoreCaseAndBrandId(code, p.getBrandId())) {
            throw ApiException.conflict("Product " + code + " already exists in this brand");
        }
        p.setCode(code);
        p.setName(req.name().trim());
        p.setManufacturer(req.manufacturer() == null || req.manufacturer().isBlank() ? null : req.manufacturer().trim());
        p.setCargoKind(req.cargoKind() == null || req.cargoKind().isBlank() ? null
                : config.require(ConfigList.CARGO_KIND, req.cargoKind(), p.getBrandId()).getCode());
        p.setDescription(req.description() == null || req.description().isBlank() ? null : req.description().trim());
        p.setActive(req.active() == null || req.active());
        Product saved = products.save(p);
        audit.record(id == null ? "PRODUCT_ADDED" : "PRODUCT_CHANGED", "Product", saved.getId(), saved.getCode());
        return toDto(saved, config.byCode(ConfigList.CARGO_KIND));
    }

    public Product load(UUID id) {
        return products.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Product", id));
    }

    private static ProductDto toDto(Product p, Map<String, ConfigItem> kinds) {
        ConfigItem k = p.getCargoKind() == null ? null : kinds.get(p.getCargoKind().toUpperCase(Locale.ROOT));
        return ProductDto.from(p, k == null ? p.getCargoKind() : k.getName(), k == null ? List.of() : List.copyOf(k.flagSet()));
    }
}
