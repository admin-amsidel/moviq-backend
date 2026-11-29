/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.BrandDtos.BrandDto;
import com.moviq.backend.entity.Brand;
import com.moviq.backend.entity.BrandLogo;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.BrandLogoRepository;
import com.moviq.backend.repository.BrandRepository;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.util.Uploads;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Brand logos: a PNG or JPEG (up to 1 MB, 32 to 4000 pixels a side), checked by its content and that it really is a
 * picture. One per brand; a new upload replaces it. Printed on the brand's invoice PDFs and package and bundle labels.
 */
@Service
@RequiredArgsConstructor
public class BrandLogoService {

    static final long MAX_LOGO = 1024L * 1024;

    private final BrandRepository brands;
    private final BrandLogoRepository logos;
    private final BrandAccess access;
    private final BrandService brandService;
    private final AuditService audit;

    /** The picture's type and size, refused when it is not a PNG or JPEG of a sensible size. */
    record Checked(String contentType, int width, int height) {
    }

    static Checked check(byte[] bytes) {
        String type = Uploads.kindOf(bytes);
        if (!"image/png".equals(type) && !"image/jpeg".equals(type)) {
            throw ApiException.badRequest("Upload the logo as a PNG or JPEG picture");
        }
        if (bytes.length > MAX_LOGO) {
            throw ApiException.badRequest("The logo is larger than 1 MB; save it smaller (a few hundred pixels wide is plenty)");
        }
        BufferedImage img;
        try {
            img = ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException | RuntimeException e) {
            img = null;
        }
        if (img == null) {
            throw ApiException.badRequest("The logo could not be read as a picture");
        }
        if (img.getWidth() < 32 || img.getHeight() < 32) {
            throw ApiException.badRequest("The logo is too small (" + img.getWidth() + " × " + img.getHeight() + " px); use at least 32 px a side");
        }
        if (img.getWidth() > 4000 || img.getHeight() > 4000) {
            throw ApiException.badRequest("The logo is too large (" + img.getWidth() + " × " + img.getHeight() + " px); use at most 4000 px a side");
        }
        return new Checked(type, img.getWidth(), img.getHeight());
    }

    @Transactional
    public BrandDto upload(CurrentUser me, UUID brandId, MultipartFile file) {
        Brand b = brand(brandId);
        access.requireManager(me, brandId);
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Choose the logo file");
        }
        if (file.getSize() > MAX_LOGO) {
            throw ApiException.badRequest("The logo is larger than 1 MB; save it smaller (a few hundred pixels wide is plenty)");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("The file could not be read");
        }
        Checked c = check(bytes);
        BrandLogo logo = logos.findByBrandId(b.getId()).orElseGet(() -> {
            BrandLogo n = new BrandLogo();
            n.setBrandId(b.getId());
            return n;
        });
        boolean replaced = logo.getId() != null;
        logo.setFileName(Uploads.safeName(file.getOriginalFilename()));
        logo.setContentType(c.contentType());
        logo.setSizeBytes(bytes.length);
        logo.setWidthPx(c.width());
        logo.setHeightPx(c.height());
        logo.setContent(bytes);
        logos.save(logo);
        b.setLogoUpdatedAt(Instant.now());
        brands.save(b);
        audit.record(replaced ? "BRAND_LOGO_REPLACED" : "BRAND_LOGO_ADDED", "Brand", b.getId(),
                b.getCode() + ": logo " + logo.getFileName() + " (" + c.width() + " × " + c.height() + " px)");
        return brandService.get(b.getId());
    }

    @Transactional
    public BrandDto remove(CurrentUser me, UUID brandId) {
        Brand b = brand(brandId);
        access.requireManager(me, brandId);
        logos.findByBrandId(b.getId()).ifPresent(logos::delete);
        b.setLogoUpdatedAt(null);
        brands.save(b);
        audit.record("BRAND_LOGO_REMOVED", "Brand", b.getId(), b.getCode() + ": logo removed");
        return brandService.get(b.getId());
    }

    /** The logo of a brand the person can see. */
    @Transactional(readOnly = true)
    public FinanceService.Download logo(UUID brandId) {
        BrandLogo l = logos.findByBrandId(brand(brandId).getId()).orElseThrow(() -> new ResourceNotFoundException("This brand has no logo"));
        return new FinanceService.Download(l.getFileName(), l.getContentType(), l.getContent());
    }

    /** The logo's bytes for documents (invoice PDFs), if the brand has one. */
    @Transactional(readOnly = true)
    public Optional<byte[]> bytes(UUID brandId) {
        return logos.findByBrandId(brandId).map(BrandLogo::getContent);
    }

    private Brand brand(UUID id) {
        return brands.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Brand", id));
    }
}
