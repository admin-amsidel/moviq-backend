/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.entity.PricingRule;
import com.moviq.backend.entity.TransferMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Rate rules and the best price for a package. */
public final class PricingDtos {

    private PricingDtos() {
    }

    public record PricingRuleDto(UUID id, UUID brandId, String name, TransferMode transferMode, String unitKind, UUID carrierId,
            String carrierName, LocalDate validFrom,
            LocalDate validTo, BigDecimal perKg, BigDecimal perCbm, BigDecimal packingCharge, BigDecimal labourCharge,
            BigDecimal transportCharge, BigDecimal minCharge, String currency, boolean active, String notes) {

        public static PricingRuleDto from(PricingRule r, String carrierName) {
            return new PricingRuleDto(r.getId(), r.getBrandId(), r.getName(), r.getTransferMode(), r.getUnitKind(), r.getCarrierId(),
                    carrierName, r.getValidFrom(),
                    r.getValidTo(), r.getPerKg(), r.getPerCbm(), r.getPackingCharge(), r.getLabourCharge(), r.getTransportCharge(),
                    r.getMinCharge(), r.getCurrency(), r.isActive(), r.getNotes());
        }
    }

    public record PricingRuleRequest(
            @NotBlank @Size(max = 120) String name,
            TransferMode transferMode,
            @Size(max = 30) String unitKind,
            UUID carrierId,
            LocalDate validFrom,
            LocalDate validTo,
            @DecimalMin("0") BigDecimal perKg,
            @DecimalMin("0") BigDecimal perCbm,
            @DecimalMin("0") BigDecimal packingCharge,
            @DecimalMin("0") BigDecimal labourCharge,
            @DecimalMin("0") BigDecimal transportCharge,
            @DecimalMin("0") BigDecimal minCharge,
            @Pattern(regexp = "^$|[A-Z]{3}") String currency,
            Boolean active,
            @Size(max = 500) String notes,
            UUID brandId) {
    }

    /** What a package needs a price for. */
    public record QuoteRequest(
            UUID brandId,
            @NotNull TransferMode transferMode,
            @Size(max = 30) String unitKind,
            /** Courier / service provider; empty = any. */
            UUID carrierId,
            /** Courier date; empty = today. */
            LocalDate date,
            @NotNull @DecimalMin("0") BigDecimal weightKg,
            @DecimalMin("0") BigDecimal volumeCbm) {
    }

    /** One matching rule with its charges for the package. */
    /**
     * One rate card's charge for a package: weight charge (kg × rate per kg) + volume charge (m³ × rate per m³) + packing +
     * labour + transport = subtotal; the total is the subtotal, or the card's minimum when that is higher.
     */
    public record QuoteLine(UUID ruleId, String ruleName, TransferMode transferMode, String unitKind, UUID carrierId, String carrierName,
            LocalDate validFrom, LocalDate validTo, BigDecimal perKg, BigDecimal perCbm, BigDecimal weightCharge, BigDecimal volumeCharge,
            BigDecimal freight, BigDecimal packingCharge, BigDecimal labourCharge, BigDecimal transportCharge, BigDecimal subtotal,
            BigDecimal minCharge, boolean minApplied, BigDecimal total, String currency) {
    }

    /** The cheapest matching rule first, then the others. */
    public record Quote(QuoteLine best, List<QuoteLine> options) {
    }
}
