/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.tools;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * Reverts the LATEST Flyway migration with its revert script, by hand and on purpose; never runs in a normal build, and
 * the backend never runs revert scripts (they live in db/revert, outside the classpath and outside Flyway's locations).
 * <p>
 * Every V&lt;n&gt;__what.sql has its revert, db/revert/V&lt;n&gt;__what__revert.sql (RevertScriptsTest checks it). The
 * script takes the change back AND deletes V&lt;n&gt; from flyway_schema_history, so the database is as before it.
 * <pre>
 * ./mvnw test -Dtest=FlywayRevertTool -Ddb.revert=8 "-Ddb.url=jdbc:postgresql://...:5432/postgres?sslmode=require" -Ddb.user=... [-Ddb.schema=logistics]
 * </pre>
 * Before changing anything it backs the schema up (DbBackupTool) into {@code -Ddb.backup} (default ../db-backups), so
 * the revert itself can be undone by a restore; {@code -Ddb.revert.no-backup=true} skips that. It refuses unless that
 * version is the latest one applied, runs the script in the schema in one transaction (the script's own begin/commit are
 * left out), and keeps it only if Flyway's history then ends below that version.
 * <p>
 * First deploy a backend without the reverted change (its start-up check refuses a database that lacks what its
 * entities have); then revert; then take the V&lt;n&gt; script out of db/migration, or the next start applies it again.
 */
class FlywayRevertTool {

    /** Next to pom.xml: the hand-run revert scripts. */
    static final Path REVERT_DIR = Path.of("db", "revert");

    private static final Pattern TX_LINE = Pattern.compile("(?im)^\\s*(begin|commit|rollback)\\s*;\\s*$");

    @Test
    @EnabledIfSystemProperty(named = "db.revert", matches = "\\d+")
    void revert() throws Exception {
        String schema = System.getProperty("db.schema", DbBackupTool.DEFAULT_SCHEMA);
        DbBackupTool.refuseForeignSchema(schema);
        Properties p = new Properties();
        p.setProperty("user", System.getProperty("db.user", "postgres"));
        p.setProperty("password", password());
        p.setProperty("prepareThreshold", "0");
        String url = System.getProperty("db.url");
        if (url == null || url.isBlank()) throw new IllegalArgumentException("Give -Ddb.url=jdbc:postgresql://...");

        if (!Boolean.getBoolean("db.revert.no-backup")) {
            try (Connection c = DriverManager.getConnection(url, p)) {
                Path dir = DbBackupTool.backupTo(c, schema, Path.of(System.getProperty("db.backup", "../db-backups")),
                        url.replaceAll("password=[^&]*", "password=***"));
                System.out.println("Safety backup before the revert: " + dir);
            }
        }
        try (Connection c = DriverManager.getConnection(url, p)) {
            revert(c, schema, System.getProperty("db.revert"));
        }
    }

    /** Runs db/revert/V&lt;version&gt;__*__revert.sql in this schema, only if that version is the latest applied; all or nothing. */
    static void revert(Connection c, String schema, String version) throws SQLException, IOException {
        String script = transactionFree(revertScript(version));
        c.setAutoCommit(false);
        try (Statement s = c.createStatement()) {
            s.execute("set local search_path to " + DbBackupTool.quote(schema));
            String latest = latest(s);
            if (!version.equals(latest)) {
                throw new IllegalStateException("V" + version + " is not the latest migration applied in " + schema
                        + " (the latest is V" + latest + "): only the latest can be reverted, one at a time");
            }
            s.execute(script);
            String now = latest(s);
            if (now != null && Integer.parseInt(now) >= Integer.parseInt(version)) {
                c.rollback();
                throw new IllegalStateException("After the revert of V" + version + " Flyway's history still ends at V" + now
                        + ": the revert script must delete its version's row; nothing was changed");
            }
            c.commit();
            System.out.println("Reverted V" + version + " in " + schema + "; Flyway's history now ends at "
                    + (now == null ? "nothing (empty schema)" : "V" + now)
                    + ". Take V" + version + " out of db/migration before the next start, or it is applied again.");
        } catch (SQLException | RuntimeException e) {
            c.rollback();
            throw e;
        }
    }

    /** The revert script for a version, from db/revert next to pom.xml. */
    static String revertScript(String version) throws IOException {
        List<Path> found = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(REVERT_DIR, "V" + version + "__*__revert.sql")) {
            ds.forEach(found::add);
        }
        if (found.size() != 1) {
            throw new IllegalStateException("Expected one db/revert/V" + version + "__*__revert.sql, found " + found.size());
        }
        return Files.readString(found.getFirst(), StandardCharsets.UTF_8);
    }

    /** The script's own begin/commit taken out, so this tool's transaction (and its check) covers all of it. */
    static String transactionFree(String script) {
        return TX_LINE.matcher(script).replaceAll("");
    }

    private static String latest(Statement s) throws SQLException {
        try (ResultSet r = s.executeQuery("select version from flyway_schema_history where success and version is not null"
                + " order by installed_rank desc limit 1")) {
            return r.next() ? r.getString(1) : null;
        }
    }

    private static String password() throws IOException {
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
