/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.entity.Partner;
import com.moviq.backend.entity.PartnerType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Customers, agents, carriers and vendors, with their bank details. */
public final class PartnerDtos {

    private PartnerDtos() {
    }

    public record PartnerDto(UUID id, UUID brandId, String code, PartnerType type, String name, String category, String contactName,
            String email, String phone, String taxId, String idNumber, String address, String city, String country, BigDecimal creditLimit,
            Integer paymentTermsDays, BigDecimal commissionRate, String territory, String bankName, String accountName,
            String accountNumber, String ifsc, String upiId, String notes, boolean active, Instant createdAt) {

        public static PartnerDto from(Partner p) {
            return new PartnerDto(p.getId(), p.getBrandId(), p.getCode(), p.getType(), p.getName(), p.getCategory(), p.getContactName(),
                    p.getEmail(), p.getPhone(), p.getTaxId(), p.getIdNumber(), p.getAddress(), p.getCity(), p.getCountry(), p.getCreditLimit(),
                    p.getPaymentTermsDays(), p.getCommissionRate(), p.getTerritory(), p.getBankName(), p.getAccountName(),
                    p.getAccountNumber(), p.getIfsc(), p.getUpiId(), p.getNotes(), p.isActive(), p.getCreatedAt());
        }
    }

    public record PartnerRequest(
            @NotBlank @Size(max = 150) String name,
            @NotNull PartnerType type,
            @Pattern(regexp = "INDIVIDUAL|CORPORATE") String category,
            @Size(max = 120) String contactName,
            @Email @Size(max = 150) String email,
            @Size(max = 30) String phone,
            @Size(max = 40) String taxId,
            /** ID proof number (Aadhaar, passport, company registration...). */
            @Size(max = 40) String idNumber,
            @Size(max = 300) String address,
            @Size(max = 80) String city,
            @Size(max = 80) String country,
            @DecimalMin("0") BigDecimal creditLimit,
            @Min(0) Integer paymentTermsDays,
            @DecimalMin("0") @DecimalMax("100") BigDecimal commissionRate,
            @Size(max = 120) String territory,
            @Size(max = 100) String bankName,
            @Size(max = 150) String accountName,
            @Pattern(regexp = "^$|[0-9]{6,18}", message = "6-18 digits") String accountNumber,
            @Pattern(regexp = "^$|[A-Za-z]{4}0[A-Za-z0-9]{6}", message = "11 characters, e.g. HDFC0001234") String ifsc,
            @Size(max = 80) String upiId,
            @Size(max = 1000) String notes,
            Boolean active,
            /** The brand it belongs to; empty = the brand picked at the top of the portal, or the user's own. */
            UUID brandId) {
    }
}
