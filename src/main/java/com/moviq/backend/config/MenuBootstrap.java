/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.config;

import com.moviq.backend.entity.MenuItem;
import com.moviq.backend.repository.CompanyRepository;
import com.moviq.backend.repository.MenuItemRepository;
import com.moviq.backend.security.Menus;
import com.moviq.backend.service.MenuAccessService;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * At every start: the menu_item table is brought in step with {@link Menus#CATALOG} (new menus added, changed ones updated,
 * removed ones deleted), and every company without menu access gets the default menus per user category.
 * Runs before the first-start data (DataSeeder).
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class MenuBootstrap implements ApplicationRunner {

    private final MenuItemRepository menus;
    private final CompanyRepository companies;
    private final MenuAccessService menuAccess;
    private final TransactionTemplate tx;

    @Override
    public void run(ApplicationArguments args) {
        tx.executeWithoutResult(status -> {
            Set<String> wanted = new HashSet<>();
            int order = 0;
            for (Menus.Def d : Menus.CATALOG) {
                wanted.add(d.code());
                MenuItem m = menus.findById(d.code()).orElseGet(MenuItem::new);
                m.setCode(d.code());
                m.setName(d.name());
                m.setDescription(d.description());
                m.setCheckpoint(d.checkpoint());
                m.setParentCode(d.parent());
                m.setPath(d.path());
                m.setIcon(d.icon());
                m.setOwnTick(Menus.OWN_TICK.contains(d.code()));
                m.setSortOrder(order++);
                menus.save(m);
            }
            menus.findAll().stream().filter(m -> !wanted.contains(m.getCode())).forEach(menus::delete);
        });
        companies.findAll().forEach(c -> menuAccess.seedDefaults(c.getId()));
        menuAccess.reload();
        log.info("Menus in step: {} checkpoints", Menus.CATALOG.size());
    }
}
