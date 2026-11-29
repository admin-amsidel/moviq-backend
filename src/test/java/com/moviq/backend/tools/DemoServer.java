/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.tools;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;

/**
 * The whole backend on http://localhost:8080 with a throw-away local PostgreSQL (started here, deleted afterwards) and
 * the demo data, kept running for a while: to try the portal, or take screenshots for a user guide. Never touches the
 * live Supabase database and never runs in a normal build.
 * <pre>./mvnw test -Dtest=DemoServer -Ddemo.minutes=30</pre>
 * Sign in as admin / Admin@123 (owner) or a demo user (ops, fleet, warehouse, finance, sales, agent, customer, driver,
 * employee) / Demo@123. The web app on http://localhost:4200 (npm start) talks to it.
 */
@EnabledIfSystemProperty(named = "demo.minutes", matches = "\\d+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT, properties = {
        "server.port=${demo.port:8080}", "app.cors.allowed-origins=http://localhost:*",
        "app.bootstrap.demo-data=true", "app.bootstrap.admin-password=Admin@123", "app.bootstrap.demo-password=Demo@123",
        "app.login.max-failed-attempts=50", "spring.datasource.hikari.maximum-pool-size=5",
        // the test resources' application.properties hides the main one: run with the real settings (only the
        // database below is different), and no mail goes out
        "spring.config.location=file:src/main/resources/application.properties", "spring.mail.username=",
        "spring.mail.password="})
class DemoServer {

    private static EmbeddedPostgres pg;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry r) throws IOException {
        pg = EmbeddedPostgres.builder().setPort(0).start();
        r.add("spring.datasource.url", () -> pg.getJdbcUrl("postgres", "postgres"));
        r.add("spring.datasource.username", () -> "postgres");
        r.add("spring.datasource.password", () -> "postgres");
    }

    @AfterAll
    static void stop() throws IOException {
        if (pg != null) pg.close();
    }

    @Test
    void run() throws InterruptedException {
        long minutes = Long.parseLong(System.getProperty("demo.minutes"));
        System.out.println("DEMO SERVER READY on http://localhost:" + System.getProperty("demo.port", "8080") + " for " + minutes + " minutes");
        Thread.sleep(minutes * 60_000);
    }
}
