/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.WarehouseDtos.InventoryDto;
import com.moviq.backend.dto.WarehouseDtos.InventoryRequest;
import com.moviq.backend.dto.WarehouseDtos.MovementDto;
import com.moviq.backend.dto.WarehouseDtos.StockChange;
import com.moviq.backend.entity.InventoryItem;
import com.moviq.backend.entity.InventoryMovement;
import com.moviq.backend.entity.MovementType;
import com.moviq.backend.entity.Product;
import com.moviq.backend.entity.Warehouse;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.BusinessRuleException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.InventoryItemRepository;
import com.moviq.backend.repository.InventoryMovementRepository;
import com.moviq.backend.repository.ProductRepository;
import com.moviq.backend.repository.WarehouseRepository;
import com.moviq.backend.util.Specs;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inventory: each product in a warehouse by stock keeping unit, with unit of measure, weight, volume, unit price and the
 * last restock. Every restock, issue or count correction is a movement with the balance after it.
 */
@Service
@RequiredArgsConstructor
public class InventoryService {

    private final InventoryItemRepository items;
    private final InventoryMovementRepository movements;
    private final WarehouseRepository warehouses;
    private final ProductRepository products;
    private final BrandAccess brands;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<InventoryDto> list(UUID warehouseId, UUID productId, String q, Boolean lowStock, Boolean active, Pageable pageable) {
        Specification<InventoryItem> spec = Specs.<InventoryItem>eq("warehouseId", warehouseId).and(Specs.eq("productId", productId))
                .and(Specs.textSearch(q, "sku")).and(Specs.eq("active", active));
        if (Boolean.TRUE.equals(lowStock)) {
            spec = spec.and((root, query, cb) -> cb.and(cb.isNotNull(root.get("reorderLevel")),
                    cb.lessThan(root.get("quantity"), root.<BigDecimal>get("reorderLevel"))));
        }
        Page<InventoryItem> page = items.findAll(spec, pageable);
        Map<UUID, String> wh = warehouses.findAllById(page.getContent().stream().map(InventoryItem::getWarehouseId).distinct().toList())
                .stream().collect(Collectors.toMap(Warehouse::getId, Warehouse::getCode));
        Map<UUID, Product> pr = products.findAllById(page.getContent().stream().map(InventoryItem::getProductId).distinct().toList())
                .stream().collect(Collectors.toMap(Product::getId, Function.identity()));
        return PageResponse.of(page, i -> InventoryDto.from(i, wh.get(i.getWarehouseId()), pr.get(i.getProductId())));
    }

    @Transactional(readOnly = true)
    public InventoryDto get(UUID id) {
        return toDto(load(id));
    }

    @Transactional
    public InventoryDto save(UUID id, InventoryRequest req) {
        InventoryItem i = id == null ? new InventoryItem() : load(id);
        Warehouse w = warehouses.findById(req.warehouseId()).orElseThrow(() -> ApiException.badRequest("Warehouse not found"));
        Product p = products.findById(req.productId()).orElseThrow(() -> ApiException.badRequest("Product not found"));
        brands.same(w.getBrandId(), p.getBrandId(), "The product");
        if (id == null) {
            i.setBrandId(w.getBrandId());
        } else {
            brands.same(i.getBrandId(), w.getBrandId(), "The warehouse");
        }
        String sku = req.sku() == null || req.sku().isBlank() ? p.getCode() + "-" + w.getCode() : req.sku().trim().toUpperCase(Locale.ROOT);
        if ((id == null || !sku.equalsIgnoreCase(i.getSku()) || !w.getId().equals(i.getWarehouseId()))
                && items.existsByWarehouseIdAndSkuIgnoreCase(w.getId(), sku)) {
            throw ApiException.conflict("SKU " + sku + " is already in warehouse " + w.getCode());
        }
        i.setWarehouseId(w.getId());
        i.setProductId(p.getId());
        i.setSku(sku);
        i.setUom(req.uom().trim().toUpperCase(Locale.ROOT));
        i.setWeightKg(req.weightKg());
        i.setVolumeCbm(req.volumeCbm());
        i.setUnitPrice(req.unitPrice());
        i.setCurrency(req.currency() == null || req.currency().isBlank() ? brands.brand(i.getBrandId()).getCurrency() : req.currency());
        i.setReorderLevel(req.reorderLevel());
        i.setActive(req.active() == null || req.active());
        boolean opening = id == null && req.quantity() != null && req.quantity().signum() > 0;
        InventoryItem saved = items.save(i);
        if (opening) {
            move(saved, MovementType.RESTOCK, req.quantity(), "OPENING", "Opening stock");
        }
        audit.record(id == null ? "INVENTORY_ADDED" : "INVENTORY_CHANGED", "Inventory", saved.getId(), saved.getSku());
        return toDto(saved);
    }

    /** Restock adds, issue takes out, adjust sets the counted quantity. */
    @Transactional
    public InventoryDto change(UUID id, StockChange req) {
        InventoryItem i = load(id);
        BigDecimal qty = req.quantity();
        BigDecimal delta = switch (req.type()) {
            case RESTOCK -> qty;
            case ISSUE -> qty.negate();
            case ADJUST -> qty.subtract(i.getQuantity());
        };
        if (req.type() != MovementType.ADJUST && qty.signum() == 0) {
            throw ApiException.badRequest("Give a quantity above zero");
        }
        if (i.getQuantity().add(delta).signum() < 0) {
            throw new BusinessRuleException("INSUFFICIENT_STOCK", "Only " + i.getQuantity().stripTrailingZeros().toPlainString() + " "
                    + i.getUom() + " in stock");
        }
        move(i, req.type(), delta, req.reference(), req.note());
        return toDto(i);
    }

    @Transactional(readOnly = true)
    public List<MovementDto> movements(UUID id) {
        load(id);
        return movements.findTop50ByInventoryIdOrderByOccurredAtDesc(id).stream().map(MovementDto::from).toList();
    }

    private void move(InventoryItem i, MovementType type, BigDecimal delta, String reference, String note) {
        i.setQuantity(i.getQuantity().add(delta));
        if (type == MovementType.RESTOCK) {
            i.setLastRestockedAt(Instant.now());
        }
        InventoryMovement m = new InventoryMovement();
        m.setBrandId(i.getBrandId());
        m.setInventoryId(i.getId());
        m.setMovementType(type);
        m.setQuantity(delta);
        m.setBalance(i.getQuantity());
        m.setReference(reference == null || reference.isBlank() ? null : reference.trim());
        m.setNote(note == null || note.isBlank() ? null : note.trim());
        m.setOccurredAt(Instant.now());
        movements.save(m);
    }

    private InventoryItem load(UUID id) {
        return items.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Inventory line", id));
    }

    private InventoryDto toDto(InventoryItem i) {
        return InventoryDto.from(i, warehouses.findById(i.getWarehouseId()).map(Warehouse::getCode).orElse(null),
                products.findById(i.getProductId()).orElse(null));
    }
}
