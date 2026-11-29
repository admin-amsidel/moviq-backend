/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

/**
 * One payment or refund record: SUCCESS (the money moved), PENDING (an online payment waiting for Razorpay), FAILED
 * (refused by the card or bank) or CANCELLED (the payment window was closed). Only SUCCESS counts.
 */
public enum PaymentRecordStatus {
    PENDING, SUCCESS, FAILED, CANCELLED
}
