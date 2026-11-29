/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.entity.InventoryItem;
import com.moviq.backend.entity.InventoryMovement;
import com.moviq.backend.entity.MovementType;
import com.moviq.backend.entity.Product;
import com.moviq.backend.entity.Warehouse;
import com.moviq.backend.entity.WarehouseType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Warehouses, products and inventory. */
public final class WarehouseDtos {

    private WarehouseDtos() {
    }

    public record WarehouseDto(UUID id, UUID brandId, String code, String name, WarehouseType warehouseType, String address, String city,
            String country, UUID stationId, String stationCode, BigDecimal capacityM2, String managerName, String phone, boolean active) {

        public static WarehouseDto from(Warehouse w, String stationCode) {
            return new WarehouseDto(w.getId(), w.getBrandId(), w.getCode(), w.getName(), w.getWarehouseType(), w.getAddress(), w.getCity(),
                    w.getCountry(), w.getStationId(), stationCode, w.getCapacityM2(), w.getManagerName(), w.getPhone(), w.isActive());
        }
    }

    public record WarehouseRequest(
            @NotBlank @Size(max = 20) String code,
            @NotBlank @Size(max = 120) String name,
            WarehouseType warehouseType,
            @Size(max = 300) String address,
            @Size(max = 80) String city,
            @Size(max = 80) String country,
            UUID stationId,
            @DecimalMin("0") BigDecimal capacityM2,
            @Size(max = 120) String managerName,
            @Size(max = 30) String phone,
            Boolean active,
            UUID brandId) {
    }

    public record ProductDto(UUID id, UUID brandId, String code, String name, String manufacturer, String cargoKind, String cargoKindName,
            List<String> flags, String description, boolean active) {

        public static ProductDto from(Product p, String kindName, List<String> flags) {
            return new ProductDto(p.getId(), p.getBrandId(), p.getCode(), p.getName(), p.getManufacturer(), p.getCargoKind(),
                    kindName, flags, p.getDescription(), p.isActive());
        }
    }

    public record ProductRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 150) String name,
            @Size(max = 150) String manufacturer,
            @Size(max = 30) String cargoKind,
            @Size(max = 1000) String description,
            Boolean active,
            UUID brandId) {
    }

    public record InventoryDto(UUID id, UUID brandId, UUID warehouseId, String warehouseCode, UUID productId, String productCode,
            String productName, String sku, String uom, BigDecimal quantity, BigDecimal weightKg, BigDecimal volumeCbm, BigDecimal unitPrice,
            String currency, BigDecimal reorderLevel, boolean lowStock, Instant lastRestockedAt, boolean active) {

        public static InventoryDto from(InventoryItem i, String warehouseCode, Product p) {
            boolean low = i.getReorderLevel() != null && i.getQuantity().compareTo(i.getReorderLevel()) < 0;
            return new InventoryDto(i.getId(), i.getBrandId(), i.getWarehouseId(), warehouseCode, i.getProductId(),
                    p == null ? null : p.getCode(), p == null ? null : p.getName(), i.getSku(), i.getUom(), i.getQuantity(), i.getWeightKg(),
                    i.getVolumeCbm(), i.getUnitPrice(), i.getCurrency(), i.getReorderLevel(), low, i.getLastRestockedAt(), i.isActive());
        }
    }

    public record InventoryRequest(
            @NotNull UUID warehouseId,
            @NotNull UUID productId,
            /** Stock keeping unit; empty = the product code and the warehouse code. */
            @Size(max = 60) String sku,
            @NotBlank @Size(max = 10) String uom,
            @DecimalMin("0") BigDecimal quantity,
            @DecimalMin("0") BigDecimal weightKg,
            @DecimalMin("0") BigDecimal volumeCbm,
            @DecimalMin("0") BigDecimal unitPrice,
            @Pattern(regexp = "^$|[A-Z]{3}") String currency,
            @DecimalMin("0") BigDecimal reorderLevel,
            Boolean active) {
    }

    /** Restock (add), issue (take out) or adjust (set the counted quantity). */
    public record StockChange(@NotNull MovementType type, @NotNull @DecimalMin("0") BigDecimal quantity, @Size(max = 60) String reference,
            @Size(max = 300) String note) {
    }

    public record MovementDto(UUID id, MovementType movementType, BigDecimal quantity, BigDecimal balance, String reference, String note,
            Instant occurredAt, String createdBy) {

        public static MovementDto from(InventoryMovement m) {
            return new MovementDto(m.getId(), m.getMovementType(), m.getQuantity(), m.getBalance(), m.getReference(), m.getNote(),
                    m.getOccurredAt(), m.getCreatedBy());
        }
    }
}
