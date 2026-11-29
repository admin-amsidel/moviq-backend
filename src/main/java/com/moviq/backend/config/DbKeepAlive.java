/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Runs a plain "SELECT 1" every few minutes (default 5) so the database connection stays in use and the pooled
 * connections stay open. Turn it off with app.db.keep-alive.enabled=false.
 */
@Slf4j
@Configuration
@EnableScheduling
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.db.keep-alive.enabled", havingValue = "true", matchIfMissing = true)
public class DbKeepAlive {

    private final JdbcTemplate jdbc;

    @Scheduled(fixedDelayString = "${app.db.keep-alive.interval:PT5M}", initialDelayString = "${app.db.keep-alive.interval:PT5M}")
    public void ping() {
        long start = System.nanoTime();
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            log.debug("DB keep-alive ok in {} ms", (System.nanoTime() - start) / 1_000_000);
        } catch (Exception e) {
            log.warn("DB keep-alive failed: {}", e.getMessage());
        }
    }
}
