/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.moviq.backend.config.AppProperties;
import com.moviq.backend.dto.FinanceDtos.Carried;
import com.moviq.backend.dto.FinanceDtos.InvoiceDetail;
import com.moviq.backend.dto.FinanceDtos.InvoiceLine;
import com.moviq.backend.entity.BookingStatus;
import com.moviq.backend.entity.Brand;
import com.moviq.backend.entity.InvoiceDocStatus;
import com.moviq.backend.util.Hashing;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** The invoice PDF renders (fonts with the rupee sign included), amounts are written the Indian way, Razorpay signatures check. */
class InvoicePdfTest {

    @Test
    void anInvoiceBecomesAPdf() throws Exception {
        Brand brand = new Brand();
        brand.setName("Amsidel Logistics");
        brand.setCode("MAIN");
        brand.setGstNumber("27AAACA1234B1Z5");
        brand.setBankName("HDFC Bank");
        brand.setAccountNumber("50200012345678");
        brand.setIfsc("HDFC0000123");
        InvoiceDetail inv = new InvoiceDetail(UUID.randomUUID(), UUID.randomUUID(), "MAIN", "Amsidel Logistics", "INV-MAIN-2026-000001", null,
                "GENERATED", 1, UUID.randomUUID(), "BKG-MAIN-2026-000001", "TRK-MAIN-7K3M9Q2XP", BookingStatus.DELIVERED, UUID.randomUUID(),
                "Bluewave Retail Pvt Ltd", "Business park, Mumbai, India", "27AAACB1010Z5", "Highway Haulers", "Ahmedabad", LocalDate.of(2026, 11, 13),
                LocalDate.of(2026, 12, 13), InvoiceDocStatus.ISSUED, false, "INR", new BigDecimal("16100.00"), new BigDecimal("1500.00"),
                new BigDecimal("400.00"), new BigDecimal("750.00"), "Waiting at port, 1 day", new BigDecimal("250.00"), new BigDecimal("18500.00"),
                new BigDecimal("18.00"), new BigDecimal("3330.00"), new BigDecimal("21830.00"), BigDecimal.ZERO, new BigDecimal("21830.00"), null, null,
                List.of(new InvoiceLine(1, "TRANSPORT", "Transportation charges", BigDecimal.ONE, new BigDecimal("16100"), new BigDecimal("16100"))),
                List.of(new Carried("Bundle", "BDL-MAIN-2026-000001", "Engines to Dubai", 2, new BigDecimal("810"), new BigDecimal("1.62"))),
                List.of(), List.of(), List.of(), Instant.now(), "manager", true, false);
        byte[] pdf = new InvoicePdf().render(inv, brand);
        assertThat(new String(pdf, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
        assertThat(pdf.length).isGreaterThan(5_000);
        // with the brand's logo: the picture goes into the PDF (bigger file, an image object inside)
        byte[] withLogo = new InvoicePdf().render(inv, brand, BrandLogoTest.picture(600, 180, "png"));
        assertThat(withLogo.length).isGreaterThan(pdf.length);
        assertThat(new String(withLogo, StandardCharsets.ISO_8859_1)).contains("/Subtype/Image");
        // an unreadable logo is left out rather than failing the invoice
        assertThat(new InvoicePdf().render(inv, brand, new byte[] {1, 2, 3}).length).isGreaterThan(5_000);
    }

    @Test
    void rupeesAreGroupedTheIndianWay() {
        assertThat(InvoicePdf.money(new BigDecimal("1234567.5"), "INR")).isEqualTo("₹12,34,567.50");
        assertThat(InvoicePdf.money(new BigDecimal("999"), "INR")).isEqualTo("₹999.00");
        assertThat(InvoicePdf.money(new BigDecimal("1234567.5"), "AED")).isEqualTo("1,234,567.50 AED");
    }

    @Test
    void amountsInWords() {
        assertThat(InvoicePdf.words(new BigDecimal("8437"), "INR")).isEqualTo("Rupees Eight Thousand Four Hundred Thirty Seven Only");
        assertThat(InvoicePdf.words(new BigDecimal("12345678.50"), "INR"))
                .isEqualTo("Rupees One Crore Twenty Three Lakh Forty Five Thousand Six Hundred Seventy Eight and Fifty Paise Only");
        assertThat(InvoicePdf.words(new BigDecimal("1250000"), "AED")).isEqualTo("One Million Two Hundred Fifty Thousand AED Only");
        assertThat(InvoicePdf.words(new BigDecimal("0.75"), "USD")).isEqualTo("Zero USD and 75/100 Only");
    }

    @Test
    void razorpaySignaturesAreChecked() {
        RazorpayClient client = new RazorpayClient(props(), RestClient.builder());
        RazorpayClient.Keys keys = new RazorpayClient.Keys("rzp_test_x", "secret");
        String good = Hashing.hmacSha256Hex("secret", "order_1|pay_1");
        assertThat(client.verifySignature(keys, "order_1", "pay_1", good)).isTrue();
        assertThat(client.verifySignature(keys, "order_1", "pay_2", good)).isFalse();
        assertThat(client.verifySignature(keys, "order_1", "pay_1", null)).isFalse();
        assertThat(keys.mode()).isEqualTo("TEST");
        assertThat(new RazorpayClient.Keys("rzp_live_x", "s").mode()).isEqualTo("LIVE");
    }

    private static AppProperties props() {
        // only the Razorpay part is read
        return org.mockito.Mockito.mock(AppProperties.class, inv -> inv.getMethod().getName().equals("razorpay")
                ? new AppProperties.Razorpay("https://api.razorpay.com/v1", null, null) : null);
    }
}
