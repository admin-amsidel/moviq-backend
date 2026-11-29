/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.AccessDtos.BrandRef;
import com.moviq.backend.dto.AccessDtos.MenuAccessEntry;
import com.moviq.backend.dto.AccessDtos.MenuNode;
import com.moviq.backend.dto.AccessDtos.MyAccess;
import com.moviq.backend.dto.AccessDtos.SaveAccess;
import com.moviq.backend.entity.AccessSubject;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.BrandService;
import com.moviq.backend.service.MenuAccessService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** My menus and brands (after sign-in), and the Menu access page. */
@Tag(name = "Menu access")
@RestController
@RequestMapping("/api/access")
@RequiredArgsConstructor
public class AccessController {

    private final MenuAccessService service;
    private final BrandService brands;

    @GetMapping("/me")
    public MyAccess me() {
        CurrentUser me = CurrentUser.get();
        Set<String> codes = service.codesOf(me);
        List<BrandRef> mine = brands.refs();
        String palette = me.allBrands() ? null : mine.stream().filter(b -> b.id().equals(me.brandId())).findFirst().map(BrandRef::palette).orElse(null);
        return new MyAccess(codes == null, codes == null ? List.of() : new ArrayList<>(codes), service.treeFor(me), me.role().name(),
                me.allBrands() ? null : me.brandId(), mine, palette);
    }

    @GetMapping("/menus")
    @Checkpoint({Menus.MENU_ACCESS})
    public List<MenuNode> menus() {
        return service.menus();
    }

    @GetMapping("/entries")
    @Checkpoint({Menus.MENU_ACCESS})
    public List<MenuAccessEntry> entries() {
        return service.entries();
    }

    @PutMapping("/{type}/{key}")
    @Checkpoint({Menus.MENU_ACCESS})
    public MenuAccessEntry save(@PathVariable AccessSubject type, @PathVariable String key, @Valid @RequestBody SaveAccess body) {
        return service.save(CurrentUser.get(), type, key, body.checkpoints());
    }
}
