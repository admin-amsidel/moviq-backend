/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import java.math.BigDecimal;
import java.math.RoundingMode;

public enum WeightUnit {
    KG(BigDecimal.ONE), LB(new BigDecimal("0.45359237"));

    private final BigDecimal toKg;

    WeightUnit(BigDecimal toKg) {
        this.toKg = toKg;
    }

    public BigDecimal toKg(BigDecimal value) {
        return value == null ? null : value.multiply(toKg).setScale(2, RoundingMode.HALF_UP);
    }
}
