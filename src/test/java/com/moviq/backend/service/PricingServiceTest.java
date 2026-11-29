/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.moviq.backend.dto.PricingDtos.QuoteLine;
import com.moviq.backend.entity.PricingRule;
import com.moviq.backend.entity.TransferMode;
import com.moviq.backend.repository.PartnerRepository;
import com.moviq.backend.repository.PricingRuleRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Automatic pricing: which rate cards fit a package, and the best (cheapest total) first. */
class PricingServiceTest {

    private static final UUID BRAND = UUID.randomUUID();
    private static final UUID OTHER_BRAND = UUID.randomUUID();
    private static final UUID MAERSK = UUID.randomUUID();
    private static final LocalDate DAY = LocalDate.of(2026, 11, 20);

    private PricingService service;

    @BeforeEach
    void setUp() {
        PricingRuleRepository rules = mock(PricingRuleRepository.class);
        PartnerRepository partners = mock(PartnerRepository.class);
        when(partners.findAllById(any())).thenReturn(List.of());
        PricingRule anySea = rule("Sea - any", TransferMode.SEA, null, null, "2", "700", "25000");
        PricingRule contract = rule("Sea - Maersk", TransferMode.SEA, "CONTAINER_SHIP", MAERSK, "1.6", "600", "22000");
        PricingRule expired = rule("Sea - last season", TransferMode.SEA, null, null, "0.5", "0", "100");
        expired.setValidTo(DAY.minusDays(1));
        PricingRule road = rule("Road", TransferMode.ROAD, null, null, "6", "1300", "5000");
        PricingRule otherBrand = rule("Sea - other brand", TransferMode.SEA, null, null, "0.1", "0", "1");
        otherBrand.setBrandId(OTHER_BRAND);
        when(rules.findByActiveTrue()).thenReturn(List.of(anySea, contract, expired, road, otherBrand));
        service = new PricingService(rules, partners, mock(ConfigService.class), mock(BrandAccess.class), mock(AuditService.class));
    }

    @Test
    void cheapestFittingCardFirstAndTheOthersListed() {
        List<QuoteLine> lines = service.matches(BRAND, TransferMode.SEA, null, null, DAY, new BigDecimal("1000"), new BigDecimal("2"));
        assertThat(lines).extracting(QuoteLine::ruleName).containsExactly("Sea - Maersk", "Sea - any");
        QuoteLine best = lines.getFirst();
        // 1000 kg x 1.6 + 2 m3 x 600 + 22000 transport
        assertThat(best.weightCharge()).isEqualByComparingTo("1600");
        assertThat(best.volumeCharge()).isEqualByComparingTo("1200");
        assertThat(best.total()).isEqualByComparingTo("24800");
    }

    @Test
    void aProvidersContractFitsOnlyThatProvider() {
        assertThat(service.matches(BRAND, TransferMode.SEA, null, UUID.randomUUID(), DAY, BigDecimal.TEN, null))
                .extracting(QuoteLine::ruleName).containsExactly("Sea - any");
        assertThat(service.matches(BRAND, TransferMode.SEA, null, MAERSK, DAY, BigDecimal.TEN, null))
                .extracting(QuoteLine::ruleName).contains("Sea - Maersk", "Sea - any");
    }

    @Test
    void cardsOutsideTheirDatesOrOfAnotherBrandNeverFit() {
        assertThat(service.matches(BRAND, TransferMode.SEA, null, null, DAY.minusDays(3), BigDecimal.TEN, null))
                .extracting(QuoteLine::ruleName).contains("Sea - last season").doesNotContain("Sea - other brand");
        assertThat(service.matches(BRAND, TransferMode.SEA, null, null, DAY, BigDecimal.TEN, null))
                .extracting(QuoteLine::ruleName).doesNotContain("Sea - last season", "Sea - other brand");
        assertThat(service.matches(BRAND, TransferMode.AIR, null, null, DAY, BigDecimal.TEN, null)).isEmpty();
    }

    private static PricingRule rule(String name, TransferMode mode, String kind, UUID carrier, String perKg, String perCbm, String transport) {
        PricingRule r = new PricingRule();
        r.setId(UUID.randomUUID());
        r.setBrandId(BRAND);
        r.setName(name);
        r.setTransferMode(mode);
        r.setUnitKind(kind);
        r.setCarrierId(carrier);
        r.setPerKg(new BigDecimal(perKg));
        r.setPerCbm(new BigDecimal(perCbm));
        r.setTransportCharge(new BigDecimal(transport));
        r.setCurrency("INR");
        return r;
    }
}
