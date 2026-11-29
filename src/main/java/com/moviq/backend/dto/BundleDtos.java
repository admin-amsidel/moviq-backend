/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.entity.BundleStatus;
import com.moviq.backend.entity.PackageStatus;
import com.moviq.backend.entity.TransferMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Bundle management: packages moved together under one ID and QR code. */
public final class BundleDtos {

    private BundleDtos() {
    }

    public record BundleRow(UUID id, UUID brandId, String bundleCode, BundleStatus status, String description, String customerName,
            String supplierName, TransferMode transferMode, String unitKind, int packageCount, BigDecimal totalWeightKg,
            BigDecimal totalVolumeCbm, BigDecimal expectedVolumeCbm, Instant createdAt) {
    }

    /** A package in a bundle (or one that could be added), with the other active bundles it is in. */
    public record BundlePackageRow(UUID packageId, String packageCode, String productCode, String description, BigDecimal weightKg,
            BigDecimal volumeCbm, PackageStatus status, String customerName, String consigneeName, String destination, boolean shared,
            Instant addedAt, String addedBy, List<String> otherBundles) {
    }

    public record BundleHistoryDto(UUID id, String action, String summary, Integer packageCount, BigDecimal totalWeightKg, String username,
            Instant occurredAt) {
    }

    public record BundleDetail(UUID id, UUID brandId, String brandCode, String brandName, String bundleCode, BundleStatus status,
            String description, UUID customerId, String customerName, UUID supplierId, String supplierName, TransferMode transferMode,
            String unitKind, String unitKindName, int packageCount, BigDecimal totalWeightKg, BigDecimal totalVolumeCbm,
            BigDecimal expectedVolumeCbm, boolean expectedVolumeAuto, String remarks, UUID bookingId, List<BundlePackageRow> packages,
            List<BundleHistoryDto> history, Instant createdAt, String createdBy, Instant updatedAt, String updatedBy,
            /** Packages may be added and removed (open bundles). */
            boolean contentsEditable,
            /** The details may be changed (open or closed bundles). */
            boolean editable) {
    }

    public record BundleRequest(
            UUID brandId,
            @Size(max = 500) String description,
            UUID customerId,
            UUID supplierId,
            @NotNull TransferMode transferMode,
            @Size(max = 30) String unitKind,
            /** Empty: the packages' total volume. */
            @DecimalMin("0") BigDecimal expectedVolumeCbm,
            @Size(max = 500) String remarks,
            /** The packages in the bundle; on a change, the full new list (empty = keep the contents as they are). */
            @Size(max = 500) List<UUID> packageIds,
            /** Put packages that are already in another active bundle in this one too (needs the "share packages" menu); empty = no. */
            Boolean allowShared) {

        public boolean share() {
            return Boolean.TRUE.equals(allowShared);
        }
    }

    public record AddPackages(@NotEmpty @Size(max = 500) List<UUID> packageIds, Boolean allowShared) {

        public boolean share() {
            return Boolean.TRUE.equals(allowShared);
        }
    }

    /** A bundle a package is in. */
    public record BundleRef(UUID id, String bundleCode, BundleStatus status) {
    }
}
