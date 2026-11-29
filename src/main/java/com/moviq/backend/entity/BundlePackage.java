/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;

/** A package in a bundle (who added it and when: the audit columns). */
@Getter
@Setter
@Entity
@Table(name = "bundle_package")
@Filter(name = BrandFilter.NAME, condition = BrandFilter.CONDITION, deduceAliasInjectionPoints = false)
public class BundlePackage extends BrandedEntity {

    @Column(name = "bundle_id", nullable = false, updatable = false)
    private UUID bundleId;

    @Column(name = "package_id", nullable = false, updatable = false)
    private UUID packageId;

    /** Added although the package was in another active bundle. */
    @Column(nullable = false)
    private boolean shared;
}
