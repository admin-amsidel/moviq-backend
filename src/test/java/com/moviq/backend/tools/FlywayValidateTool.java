/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.tools;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Read only: checks a database's Flyway history against the migrations in the code, as the backend's start does,
 * without starting it or running anything (no migrate, no callbacks). Run it before a deploy, or when a start fails
 * with "checksum mismatch". Never runs in a normal build.
 * <pre>./mvnw test -Dtest=FlywayValidateTool -Ddb.validate=true "-Ddb.url=..." -Ddb.user=... [-Ddb.schema=logistics]</pre>
 */
class FlywayValidateTool {

    @Test
    @EnabledIfSystemProperty(named = "db.validate", matches = "true")
    void validate() throws Exception {
        String schema = System.getProperty("db.schema", DbBackupTool.DEFAULT_SCHEMA);
        Flyway flyway = Flyway.configure()
                .dataSource(System.getProperty("db.url"), System.getProperty("db.user", "postgres"), password())
                .locations("classpath:db/migration").schemas(schema).defaultSchema(schema)
                .skipDefaultCallbacks(true)
                // a new migration not applied yet is fine: the backend's start applies it before it validates
                .ignoreMigrationPatterns("*:pending")
                .load();
        for (MigrationInfo i : flyway.info().all()) {
            System.out.printf("V%-4s %-28s %-10s checksum %s%n", i.getVersion(), i.getDescription(), i.getState(), i.getChecksum());
        }
        var result = flyway.validateWithResult();
        if (!result.validationSuccessful) {
            result.invalidMigrations.forEach(m -> System.out.println("INVALID V" + m.version + ": " + m.errorDetails.errorMessage));
            throw new IllegalStateException("Flyway validation FAILED for schema " + schema + ": the backend would not start");
        }
        System.out.println("VALID: the history of " + schema + " matches the code; the backend's Flyway check will pass.");
    }

    private static String password() throws Exception {
        String given = System.getProperty("db.password");
        if (given != null) return given;
        Path secrets = Path.of("secrets.properties");
        if (Files.exists(secrets)) {
            Properties p = new Properties();
            try (InputStream in = Files.newInputStream(secrets)) {
                p.load(in);
            }
            String v = p.getProperty("spring.datasource.password");
            if (v != null) return v;
        }
        throw new IllegalArgumentException("No password: give -Ddb.password=... or set spring.datasource.password in secrets.properties");
    }
}
