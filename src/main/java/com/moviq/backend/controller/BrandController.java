/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.BrandDtos.BrandDto;
import com.moviq.backend.dto.BrandDtos.BrandRequest;
import com.moviq.backend.dto.HomeDtos.Home;
import com.moviq.backend.dto.Option;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.BrandLogoService;
import com.moviq.backend.service.BrandService;
import com.moviq.backend.service.FinanceService;
import com.moviq.backend.service.HomeService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Brands and the home page. */
@Tag(name = "Brands")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class BrandController {

    private final BrandService service;
    private final HomeService home;
    private final BrandLogoService logos;

    @GetMapping("/home")
    @Checkpoint({Menus.HOME})
    public Home home() {
        return home.home(CurrentUser.get());
    }

    @GetMapping("/brands")
    @Checkpoint({Menus.BRANDS})
    public List<BrandDto> list() {
        return service.list();
    }

    /** The brands I may pick, for forms and filters; everyone signed in. */
    @GetMapping("/brands/options")
    public List<Option> options() {
        return service.options();
    }

    @GetMapping("/brands/{id}")
    @Checkpoint({Menus.BRANDS})
    public BrandDto get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping("/brands")
    @Checkpoint({Menus.BRANDS})
    @ResponseStatus(HttpStatus.CREATED)
    public BrandDto create(@Valid @RequestBody BrandRequest body) {
        return service.save(CurrentUser.get(), null, body);
    }

    @PutMapping("/brands/{id}")
    @Checkpoint({Menus.BRANDS})
    public BrandDto update(@PathVariable UUID id, @Valid @RequestBody BrandRequest body) {
        return service.save(CurrentUser.get(), id, body);
    }

    /** The brand's logo (PNG or JPEG up to 1 MB), printed on its invoices and labels; a new one replaces the old. */
    @PostMapping(path = "/brands/{id}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Checkpoint({Menus.BRANDS})
    public BrandDto uploadLogo(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        return logos.upload(CurrentUser.get(), id, file);
    }

    @DeleteMapping("/brands/{id}/logo")
    @Checkpoint({Menus.BRANDS})
    public BrandDto removeLogo(@PathVariable UUID id) {
        return logos.remove(CurrentUser.get(), id);
    }

    /** Anyone signed in who can see the brand (labels, pages); the address carries ?v=<logoUpdatedAt>, so it may be cached. */
    @GetMapping("/brands/{id}/logo")
    public ResponseEntity<byte[]> logo(@PathVariable UUID id) {
        FinanceService.Download d = logos.logo(id);
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(d.fileName()).build().toString())
                .contentType(MediaType.parseMediaType(d.contentType())).body(d.content());
    }
}
