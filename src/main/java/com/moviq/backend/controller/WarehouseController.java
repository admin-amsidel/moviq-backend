/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.Option;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.WarehouseDtos.InventoryDto;
import com.moviq.backend.dto.WarehouseDtos.InventoryRequest;
import com.moviq.backend.dto.WarehouseDtos.MovementDto;
import com.moviq.backend.dto.WarehouseDtos.ProductDto;
import com.moviq.backend.dto.WarehouseDtos.ProductRequest;
import com.moviq.backend.dto.WarehouseDtos.StockChange;
import com.moviq.backend.dto.WarehouseDtos.WarehouseDto;
import com.moviq.backend.dto.WarehouseDtos.WarehouseRequest;
import com.moviq.backend.entity.WarehouseType;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.InventoryService;
import com.moviq.backend.service.ProductService;
import com.moviq.backend.service.WarehouseService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Warehouses, products and inventory. */
@Tag(name = "Warehouse")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class WarehouseController {

    private final WarehouseService warehouses;
    private final ProductService products;
    private final InventoryService inventory;

    @GetMapping("/warehouses")
    @Checkpoint({Menus.WAREHOUSES})
    public PageResponse<WarehouseDto> warehouses(@RequestParam(required = false) String q, @RequestParam(required = false) WarehouseType type,
            @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String sort) {
        return warehouses.list(q, type, active, PageRequests.of(page, size, sort, "+name"));
    }

    @GetMapping("/warehouses/options")
    @Checkpoint({Menus.WAREHOUSES, Menus.INVENTORY})
    public List<Option> warehouseOptions() {
        return warehouses.options();
    }

    @PostMapping("/warehouses")
    @Checkpoint({Menus.WAREHOUSE_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public WarehouseDto addWarehouse(@Valid @RequestBody WarehouseRequest body) {
        return warehouses.save(null, body);
    }

    @PutMapping("/warehouses/{id}")
    @Checkpoint({Menus.WAREHOUSE_EDIT})
    public WarehouseDto changeWarehouse(@PathVariable UUID id, @Valid @RequestBody WarehouseRequest body) {
        return warehouses.save(id, body);
    }

    @GetMapping("/products")
    @Checkpoint({Menus.PRODUCTS})
    public PageResponse<ProductDto> products(@RequestParam(required = false) String q, @RequestParam(required = false) String cargoKind,
            @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String sort) {
        return products.list(q, cargoKind, active, PageRequests.of(page, size, sort, "+name"));
    }

    @GetMapping("/products/options")
    @Checkpoint({Menus.PRODUCTS, Menus.INVENTORY})
    public List<Option> productOptions() {
        return products.options();
    }

    @PostMapping("/products")
    @Checkpoint({Menus.WAREHOUSE_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDto addProduct(@Valid @RequestBody ProductRequest body) {
        return products.save(null, body);
    }

    @PutMapping("/products/{id}")
    @Checkpoint({Menus.WAREHOUSE_EDIT})
    public ProductDto changeProduct(@PathVariable UUID id, @Valid @RequestBody ProductRequest body) {
        return products.save(id, body);
    }

    @GetMapping("/inventory")
    @Checkpoint({Menus.INVENTORY})
    public PageResponse<InventoryDto> inventory(@RequestParam(required = false) UUID warehouseId, @RequestParam(required = false) UUID productId,
            @RequestParam(required = false) String q, @RequestParam(required = false) Boolean lowStock,
            @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String sort) {
        return inventory.list(warehouseId, productId, q, lowStock, active, PageRequests.of(page, size, sort, "+sku"));
    }

    @PostMapping("/inventory")
    @Checkpoint({Menus.WAREHOUSE_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public InventoryDto addInventory(@Valid @RequestBody InventoryRequest body) {
        return inventory.save(null, body);
    }

    @PutMapping("/inventory/{id}")
    @Checkpoint({Menus.WAREHOUSE_EDIT})
    public InventoryDto changeInventory(@PathVariable UUID id, @Valid @RequestBody InventoryRequest body) {
        return inventory.save(id, body);
    }

    @PostMapping("/inventory/{id}/stock")
    @Checkpoint({Menus.STOCK_MOVE})
    public InventoryDto stock(@PathVariable UUID id, @Valid @RequestBody StockChange body) {
        return inventory.change(id, body);
    }

    @GetMapping("/inventory/{id}/movements")
    @Checkpoint({Menus.INVENTORY})
    public List<MovementDto> movements(@PathVariable UUID id) {
        return inventory.movements(id);
    }
}
