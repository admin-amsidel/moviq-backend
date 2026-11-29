/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.dto;

import java.util.UUID;

/** A small id/label pair for drop-downs. */
public record Option(UUID id, String code, String label) {
}
