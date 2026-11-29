/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.config;

import com.moviq.backend.repository.CompanyRepository;
import com.moviq.backend.service.ConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** At start: each company without them gets the default kinds of fleet unit and kinds of cargo. */
@Component
@Order(1)
@RequiredArgsConstructor
public class MasterDataBootstrap implements ApplicationRunner {

    private final CompanyRepository companies;
    private final ConfigService config;

    @Override
    public void run(ApplicationArguments args) {
        companies.findAll().forEach(c -> {
            config.seedDefaults(c.getId());
        });
    }
}
