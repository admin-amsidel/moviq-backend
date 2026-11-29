/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The home page after sign-in: the brand(s) I work with and what they run. */
public final class HomeDtos {

    private HomeDtos() {
    }

    public record BrandFigures(long customers, long partners, long fleet, long crew, long stations, long warehouses, long products,
            long inventoryLines, long lowStock, long pricingRules, Map<String, Long> fleetByClass, long licencesExpiring) {
    }

    public record BrandCard(UUID id, String code, String name, String category, String tagline, String about, String address,
            String contactNumber, String email, String website, String gstNumber, String owners, LocalDate launchedDate, String currency,
            String palette, String bankName, String accountNumber, String ifsc, String upiId, BrandFigures figures) {
    }

    public record Home(String greetingName, String role, boolean allBrands, List<BrandCard> brands) {
    }
}
