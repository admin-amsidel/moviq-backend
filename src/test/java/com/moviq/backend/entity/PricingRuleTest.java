/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** A rate rule's charge for a package: per kg and per m3, plus packing, labour and transport, at least the minimum. */
class PricingRuleTest {

    @Test
    void totalAddsFreightAndFixedCharges() {
        PricingRule r = rule("5", "1000", "800", "600", "4500", "0");
        // 120 kg x 5 + 0.5 m3 x 1000 = 1100 freight; + 800 + 600 + 4500
        assertThat(r.freight(new BigDecimal("120"), new BigDecimal("0.5"))).isEqualByComparingTo("1100");
        assertThat(r.total(new BigDecimal("120"), new BigDecimal("0.5"))).isEqualByComparingTo("7000");
    }

    @Test
    void breakdownFollowsTheFormula() {
        PricingRule r = rule("5", "1000", "800", "600", "4500", "0");
        // weight charge = 120 x 5; volume charge = 0.5 x 1000; total = 600 + 500 + 800 + 600 + 4500
        assertThat(r.weightCharge(new BigDecimal("120"))).isEqualByComparingTo("600");
        assertThat(r.volumeCharge(new BigDecimal("0.5"))).isEqualByComparingTo("500");
        assertThat(r.subtotal(new BigDecimal("120"), new BigDecimal("0.5"))).isEqualByComparingTo("7000");
        assertThat(r.volumeCharge(null)).isEqualByComparingTo("0");
    }

    @Test
    void neverBelowTheMinimum() {
        PricingRule r = rule("18", "0", "50", "0", "0", "150");
        assertThat(r.total(new BigDecimal("2"), null)).isEqualByComparingTo("150");
    }

    @Test
    void appliesOnlyBetweenItsCourierDates() {
        PricingRule r = rule("1", "0", "0", "0", "0", "0");
        r.setValidFrom(LocalDate.of(2026, 11, 1));
        r.setValidTo(LocalDate.of(2026, 11, 30));
        assertThat(r.appliesOn(LocalDate.of(2026, 11, 15))).isTrue();
        assertThat(r.appliesOn(LocalDate.of(2026, 12, 1))).isFalse();
        assertThat(r.appliesOn(LocalDate.of(2026, 10, 31))).isFalse();
    }

    @Test
    void poundsBecomeKilograms() {
        assertThat(WeightUnit.LB.toKg(new BigDecimal("1000"))).isEqualByComparingTo("453.59");
        assertThat(WeightUnit.KG.toKg(new BigDecimal("1000"))).isEqualByComparingTo("1000");
    }

    private static PricingRule rule(String perKg, String perCbm, String packing, String labour, String transport, String min) {
        PricingRule r = new PricingRule();
        r.setPerKg(new BigDecimal(perKg));
        r.setPerCbm(new BigDecimal(perCbm));
        r.setPackingCharge(new BigDecimal(packing));
        r.setLabourCharge(new BigDecimal(labour));
        r.setTransportCharge(new BigDecimal(transport));
        r.setMinCharge(new BigDecimal(min));
        return r;
    }
}
