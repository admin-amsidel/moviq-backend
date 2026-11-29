/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.BundleDtos.AddPackages;
import com.moviq.backend.dto.BundleDtos.BundleDetail;
import com.moviq.backend.dto.BundleDtos.BundlePackageRow;
import com.moviq.backend.dto.BundleDtos.BundleRequest;
import com.moviq.backend.dto.BundleDtos.BundleRow;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.entity.BundleStatus;
import com.moviq.backend.entity.TransferMode;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.BundleService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Packaging")
@RestController
@RequestMapping("/api/bundles")
@RequiredArgsConstructor
public class BundleController {

    private final BundleService service;

    @GetMapping
    @Checkpoint({Menus.BUNDLES})
    public PageResponse<BundleRow> list(@RequestParam(required = false) String q, @RequestParam(required = false) BundleStatus status,
            @RequestParam(required = false) TransferMode mode, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String sort) {
        return service.list(q, status, mode, PageRequests.of(page, size, sort, "-createdAt"));
    }

    @GetMapping("/{id}")
    @Checkpoint({Menus.BUNDLES, Menus.PACKAGE_SCAN})
    public BundleDetail get(@PathVariable UUID id) {
        return service.get(id);
    }

    /** A scanned bundle QR code (its link) or a typed bundle ID. */
    @GetMapping("/by-code")
    @Checkpoint({Menus.BUNDLES, Menus.PACKAGE_SCAN})
    public BundleDetail byCode(@RequestParam String code) {
        return service.byCode(code);
    }

    /** Packages that could be added: of the bundle's brand (or the brand being worked in), registered or already bundled. */
    @GetMapping("/candidates")
    @Checkpoint({Menus.BUNDLE_EDIT})
    public List<BundlePackageRow> candidates(@RequestParam(required = false) UUID bundleId, @RequestParam(required = false) String q) {
        return service.candidates(bundleId, q);
    }

    @PostMapping
    @Checkpoint({Menus.BUNDLE_EDIT})
    @ResponseStatus(HttpStatus.CREATED)
    public BundleDetail create(@Valid @RequestBody BundleRequest body) {
        return service.create(body);
    }

    @PutMapping("/{id}")
    @Checkpoint({Menus.BUNDLE_EDIT})
    public BundleDetail update(@PathVariable UUID id, @Valid @RequestBody BundleRequest body) {
        return service.update(id, body);
    }

    @PostMapping("/{id}/packages")
    @Checkpoint({Menus.BUNDLE_EDIT})
    public BundleDetail add(@PathVariable UUID id, @Valid @RequestBody AddPackages body) {
        return service.addPackages(id, body.packageIds(), body.share());
    }

    @DeleteMapping("/{id}/packages/{packageId}")
    @Checkpoint({Menus.BUNDLE_EDIT})
    public BundleDetail remove(@PathVariable UUID id, @PathVariable UUID packageId) {
        return service.removePackage(id, packageId);
    }

    @PostMapping("/{id}/close")
    @Checkpoint({Menus.BUNDLE_EDIT})
    public BundleDetail close(@PathVariable UUID id) {
        return service.close(id);
    }

    @PostMapping("/{id}/reopen")
    @Checkpoint({Menus.BUNDLE_EDIT})
    public BundleDetail reopen(@PathVariable UUID id) {
        return service.reopen(id);
    }

    @PostMapping("/{id}/cancel")
    @Checkpoint({Menus.BUNDLE_EDIT})
    public BundleDetail cancel(@PathVariable UUID id, @RequestBody(required = false) Map<String, String> body) {
        return service.cancel(id, body == null ? null : body.get("reason"));
    }
}
