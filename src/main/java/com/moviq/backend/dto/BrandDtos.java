/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import com.moviq.backend.entity.Brand;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class BrandDtos {

    private BrandDtos() {
    }

    public record BrandDto(UUID id, String code, String name, boolean active, String category, String tagline, String about, String address,
            String gstNumber, String contactNumber, String email, String website, String currency, String colorPalette, String timeZone,
            String owners, LocalDate launchedDate, String bankName, String accountName, String accountNumber, String ifsc, String upiId,
            String razorpayKeyId, boolean razorpayReady, long users, Instant createdAt,
            /** When its logo was uploaded (empty = none); the logo is GET /api/brands/{id}/logo. */
            Instant logoUpdatedAt) {

        public static BrandDto from(Brand b, long users) {
            return new BrandDto(b.getId(), b.getCode(), b.getName(), b.isActive(), b.getCategory(), b.getTagline(), b.getAbout(),
                    b.getAddress(), b.getGstNumber(), b.getContactNumber(), b.getEmail(), b.getWebsite(), b.getCurrency(),
                    b.getColorPalette(), b.getTimeZone(), b.getOwners(), b.getLaunchedDate(), b.getBankName(), b.getAccountName(),
                    b.getAccountNumber(), b.getIfsc(), b.getUpiId(), b.getRazorpayKeyId(), b.razorpayReady(), users, b.getCreatedAt(), b.getLogoUpdatedAt());
        }
    }

    public record BrandRequest(
            /** 1 to 4 letters: part of the brand's numbers and tracking IDs (TRK-MAIN-...). */
            @NotBlank @Pattern(regexp = "[A-Za-z]{1,4}", message = "1 to 4 letters") String code,
            @NotBlank @Size(max = 150) String name,
            Boolean active,
            @Size(max = 60) String category,
            @Size(max = 200) String tagline,
            @Size(max = 1000) String about,
            @Size(max = 500) String address,
            @Size(max = 15) String gstNumber,
            @Size(max = 20) String contactNumber,
            @Email @Size(max = 150) String email,
            @Size(max = 150) String website,
            @Pattern(regexp = "[A-Z]{3}", message = "ISO 4217 code, e.g. INR") String currency,
            @Size(max = 20) String colorPalette,
            @Size(max = 50) String timeZone,
            @Size(max = 500) String owners,
            LocalDate launchedDate,
            @Size(max = 100) String bankName,
            @Size(max = 150) String accountName,
            @Pattern(regexp = "^$|[0-9]{6,18}", message = "6-18 digits") String accountNumber,
            @Pattern(regexp = "^$|[A-Za-z]{4}0[A-Za-z0-9]{6}", message = "11 characters, e.g. HDFC0001234") String ifsc,
            @Size(max = 80) String upiId,
            @Size(max = 40) String razorpayKeyId,
            /** Empty keeps the saved secret. */
            @Size(max = 100) String razorpayKeySecret) {
    }
}
