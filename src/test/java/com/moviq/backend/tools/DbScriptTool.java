/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.tools;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Runs a hand-written data script (e.g. db/cleanup/*.sql) in Moviq's schema, in ONE transaction, by hand and on
 * purpose; never in a normal build. Prints every table's row count before and after. With
 * {@code -Ddb.script.dry-run=true} everything is rolled back at the end: a rehearsal on the real data.
 * <pre>
 * ./mvnw test -Dtest=DbScriptTool -Ddb.script=db/cleanup/....sql -Ddb.script.dry-run=true "-Ddb.url=..." -Ddb.user=... [-Ddb.schema=logistics]
 * </pre>
 * Take a backup first (DbBackupTool). The password comes from -Ddb.password, else secrets.properties.
 */
class DbScriptTool {

    @Test
    @EnabledIfSystemProperty(named = "db.script", matches = ".+")
    void run() throws Exception {
        String schema = System.getProperty("db.schema", DbBackupTool.DEFAULT_SCHEMA);
        DbBackupTool.refuseForeignSchema(schema);
        boolean dryRun = Boolean.getBoolean("db.script.dry-run");
        Path file = Path.of(System.getProperty("db.script"));
        String script = FlywayRevertTool.transactionFree(Files.readString(file));
        Properties p = new Properties();
        p.setProperty("user", System.getProperty("db.user", "postgres"));
        p.setProperty("password", password());
        p.setProperty("prepareThreshold", "0");
        try (Connection c = DriverManager.getConnection(System.getProperty("db.url"), p)) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                s.execute("set local search_path to " + DbBackupTool.quote(schema));
                Map<String, Long> before = counts(s, schema);
                s.execute(script);
                Map<String, Long> after = counts(s, schema);
                System.out.printf("%n%-28s %8s %8s%n", "TABLE IN " + schema, "BEFORE", "AFTER");
                before.forEach((t, n) -> {
                    long a = after.getOrDefault(t, 0L);
                    System.out.printf("%-28s %8d %8d%s%n", t, n, a, a != n ? "   (" + (a - n) + ")" : "");
                });
                if (dryRun) {
                    c.rollback();
                    System.out.println("DRY RUN: " + file + " ran without errors and was ROLLED BACK; nothing changed.");
                } else {
                    c.commit();
                    System.out.println("COMMITTED: " + file + " in " + schema + ".");
                }
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                System.out.println("FAILED, rolled back, nothing changed: " + e.getMessage());
                throw e;
            }
        }
    }

    private static Map<String, Long> counts(Statement s, String schema) throws SQLException {
        Map<String, Long> names = new LinkedHashMap<>();
        try (ResultSet r = s.executeQuery("select tablename from pg_tables where schemaname = '" + schema.replace("'", "''")
                + "' order by tablename")) {
            while (r.next()) names.put(r.getString(1), 0L);
        }
        for (String t : names.keySet()) {
            try (ResultSet r = s.executeQuery("select count(*) from " + DbBackupTool.quote(schema) + "." + DbBackupTool.quote(t))) {
                r.next();
                names.put(t, r.getLong(1));
            }
        }
        return names;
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
