/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.config;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** All {@code app.*} settings in one typed place. */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @DefaultValue Db db,
        @DefaultValue Jwt jwt,
        @DefaultValue Cors cors,
        @DefaultValue Login login,
        @DefaultValue Bootstrap bootstrap,
        @DefaultValue Mail mail,
        @DefaultValue Razorpay razorpay,
        @DefaultValue Finance finance,
        @DefaultValue Tracking tracking,
        @DefaultValue("http://localhost:4200") String webUrl) {

    public record Jwt(String secret, @DefaultValue("moviq-backend") String issuer,
            @DefaultValue("60") int accessTokenMinutes, @DefaultValue("7") int refreshTokenDays) {
    }

    /** The database schema that holds all of this application's tables (Flyway creates it). */
    public record Db(@DefaultValue("logistics") String schema) {
    }

    public record Cors(@DefaultValue("http://localhost:4200") List<String> allowedOrigins) {
    }

    public record Login(@DefaultValue("5") int maxFailedAttempts) {
    }

    public record Bootstrap(@DefaultValue("AMS") String companyCode,
            @DefaultValue("Amsidel Logistics") String companyName,
            @DefaultValue("admin") String adminUsername,
            String adminPassword,
            @DefaultValue("true") boolean demoData,
            String demoPassword) {
    }

    public record Mail(@DefaultValue("no-reply@example.com") String from,
            @DefaultValue("Moviq Portal") String fromName,
            String alwaysCc) {
    }

    public record Razorpay(@DefaultValue("https://api.razorpay.com/v1") String api, String keyId, String keySecret) {

        public boolean configured() {
            return keyId != null && !keyId.isBlank() && keySecret != null && !keySecret.isBlank();
        }
    }

    public record Finance(@DefaultValue("INR") String currency, @DefaultValue("18") BigDecimal defaultTaxRate,
            @DefaultValue("30") int paymentTermsDays) {
    }

    public record Tracking(@DefaultValue("false") boolean simulatorEnabled, @DefaultValue("15") int staleMinutes,
            @DefaultValue("5") int maxFutureSkewMinutes) {
    }
}
