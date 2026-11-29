/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import com.moviq.backend.dto.ConfigDtos.CodeOption;
import com.moviq.backend.dto.ConfigDtos.ConfigItemDto;
import com.moviq.backend.dto.ConfigDtos.ConfigItemRequest;
import com.moviq.backend.entity.ConfigList;
import com.moviq.backend.security.Checkpoint;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.ConfigService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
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

/** The owner's lists: kinds of fleet unit and kinds of cargo. */
@Tag(name = "Configuration")
@RestController
@RequestMapping("/api/config")
@RequiredArgsConstructor
public class ConfigController {

    private final ConfigService config;

    @GetMapping("/{list}")
    @Checkpoint({Menus.CONFIG})
    public List<ConfigItemDto> list(@PathVariable ConfigList list) {
        return config.list(list);
    }

    /** Pick lists for forms; everyone signed in. */
    @GetMapping("/{list}/options")
    public List<CodeOption> options(@PathVariable ConfigList list, @RequestParam(required = false) UUID brandId) {
        return config.options(list, brandId);
    }

    @PostMapping("/{list}")
    @Checkpoint({Menus.CONFIG})
    @ResponseStatus(HttpStatus.CREATED)
    public ConfigItemDto add(@PathVariable ConfigList list, @Valid @RequestBody ConfigItemRequest body) {
        return config.save(list, null, body);
    }

    @PutMapping("/{list}/{id}")
    @Checkpoint({Menus.CONFIG})
    public ConfigItemDto change(@PathVariable ConfigList list, @PathVariable UUID id, @Valid @RequestBody ConfigItemRequest body) {
        return config.save(list, id, body);
    }

    @DeleteMapping("/{list}/{id}")
    @Checkpoint({Menus.CONFIG})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable ConfigList list, @PathVariable UUID id) {
        config.delete(list, id);
    }
}
