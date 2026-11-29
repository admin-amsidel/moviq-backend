/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.dto.PricingDtos.QuoteLine;
import com.moviq.backend.entity.ChargeMethod;
import com.moviq.backend.entity.PackageStatus;
import com.moviq.backend.entity.Priority;
import com.moviq.backend.entity.TransferMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Packaging management: packages with their parties, route (legs), charge and history. */
public final class PackagingDtos {

    private PackagingDtos() {
    }

    /** A package in a list. */
    public record PackageRow(UUID id, UUID brandId, String packageCode, PackageStatus status, String productCode, String description,
            String customerName, String consigneeName, String origin, String destination, String startStationCode,
            String destinationStationCode, List<TransferMode> transferModes, Priority priority, Instant pickupAt,
            Instant expectedDeliveryAt, BigDecimal weightKg, BigDecimal volumeCbm, ChargeMethod chargeMethod, BigDecimal totalCharge,
            String currency, Instant createdAt) {
    }

    public record StationRef(UUID id, String code, String name, Double latitude, Double longitude) {
    }

    public record LegDto(UUID id, int seq, StationRef from, StationRef to, TransferMode transferMode, String unitKind, UUID carrierId,
            String carrierName, Instant plannedDeparture, Instant plannedArrival, String notes) {
    }

    public record HistoryDto(UUID id, String action, String summary, ChargeMethod chargeMethod, String pricingRuleName,
            BigDecimal totalCharge, String currency, String username, Instant occurredAt) {
    }

    /** Everything about one package: what its QR code opens. */
    public record PackageDetail(UUID id, UUID brandId, String brandCode, String brandName, String packageCode, PackageStatus status,
            UUID productId, String productCode, String productName, String cargoKind, String cargoKindName, List<String> hazardFlags,
            String description, BigDecimal quantity,
            UUID supplierId, String supplierName, UUID customerId, String customerName, String productOwner,
            String consignorName, String consignorAddress, String consignorIdNo,
            String consigneeName, String consigneePhone, String consigneeAddress,
            String origin, String destination, List<TransferMode> transferModes, Priority priority,
            StationRef startStation, StationRef destinationStation, Instant pickupAt, Instant expectedDeliveryAt, List<LegDto> legs,
            BigDecimal weightKg, BigDecimal volumeCbm, ChargeMethod chargeMethod, UUID pricingRuleId, String pricingRuleName,
            TransferMode pricingMode, String unitKind, UUID carrierId, String carrierName,
            BigDecimal weightCharge, BigDecimal volumeCharge, BigDecimal packingCharge, BigDecimal labourCharge, BigDecimal transportCharge,
            boolean minChargeApplied, BigDecimal totalCharge, String currency, UUID bundleId, UUID bookingId, String notes,
            List<HistoryDto> history, List<com.moviq.backend.dto.BundleDtos.BundleRef> bundles, Instant createdAt, String createdBy, Instant updatedAt, String updatedBy, boolean editable) {
    }

    public record LegRequest(
            UUID fromStationId,
            UUID toStationId,
            @NotNull TransferMode transferMode,
            @Size(max = 30) String unitKind,
            UUID carrierId,
            Instant plannedDeparture,
            Instant plannedArrival,
            @Size(max = 300) String notes) {
    }

    public record PackageRequest(
            UUID brandId,
            // product & package
            UUID productId,
            @Size(max = 40) String productCode,
            @Size(max = 500) String description,
            @DecimalMin("0.001") BigDecimal quantity,
            UUID supplierId,
            @NotNull UUID customerId,
            @Size(max = 150) String productOwner,
            // consignor
            @NotBlank @Size(max = 150) String consignorName,
            @Size(max = 300) String consignorAddress,
            @Size(max = 40) String consignorIdNo,
            // consignee
            @NotBlank @Size(max = 150) String consigneeName,
            @Size(max = 30) String consigneePhone,
            @NotBlank @Size(max = 300) String consigneeAddress,
            // route
            @Size(max = 150) String origin,
            @Size(max = 150) String destination,
            @NotEmpty List<TransferMode> transferModes,
            Priority priority,
            UUID startStationId,
            UUID destinationStationId,
            Instant pickupAt,
            Instant expectedDeliveryAt,
            @Valid @Size(max = 20) List<LegRequest> legs,
            // charge
            @DecimalMin("0") BigDecimal weightKg,
            @DecimalMin("0") BigDecimal volumeCbm,
            @NotNull ChargeMethod chargeMethod,
            @DecimalMin("0") BigDecimal packingCharge,
            @DecimalMin("0") BigDecimal labourCharge,
            @DecimalMin("0") BigDecimal transportCharge,
            @Pattern(regexp = "^$|[A-Z]{3}") String currency,
            TransferMode pricingMode,
            @Size(max = 30) String unitKind,
            UUID carrierId,
            /** The rate card the person picked among the fitting ones; empty = the best (cheapest). */
            UUID pricingRuleId,
            @Size(max = 500) String notes) {
    }

    /** The automatic price for a package being filled in (Packaging users need not open the Pricing menu). */
    public record PackageQuoteRequest(
            UUID brandId,
            @NotNull TransferMode transferMode,
            @Size(max = 30) String unitKind,
            UUID carrierId,
            /** The pickup date; empty = today. */
            LocalDate date,
            @NotNull @DecimalMin("0") BigDecimal weightKg,
            @DecimalMin("0") BigDecimal volumeCbm) {
    }

    public record PackageQuote(QuoteLine best, List<QuoteLine> options) {
    }
}
