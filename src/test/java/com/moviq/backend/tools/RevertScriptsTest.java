/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.tools;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs in every build, without a database: every migration has its hand-run revert script, which also deletes its
 * Flyway history row, and no revert script can ever be picked up by Flyway.
 */
class RevertScriptsTest {

    private static final Pattern MIGRATION = Pattern.compile("V(\\d+)__(.+)\\.sql");

    @Test
    void everyMigrationHasARevertThatDeletesItsHistoryRow() throws Exception {
        Resource[] migrations = new PathMatchingResourcePatternResolver().getResources("classpath:db/migration/V*__*.sql");
        assertThat(migrations).isNotEmpty();
        List<String> problems = new ArrayList<>();
        for (Resource m : migrations) {
            Matcher v = MIGRATION.matcher(m.getFilename());
            if (!v.matches()) continue;
            Path revert = FlywayRevertTool.REVERT_DIR.resolve("V" + v.group(1) + "__" + v.group(2) + "__revert.sql");
            if (!Files.exists(revert)) {
                problems.add(m.getFilename() + ": no " + revert);
                continue;
            }
            String sql = Files.readString(revert);
            if (!Pattern.compile("delete from flyway_schema_history where version (=|in) \\(?[^;]*'" + v.group(1) + "'").matcher(sql).find()) {
                problems.add(revert + ": does not delete version '" + v.group(1) + "' from flyway_schema_history");
            }
        }
        assertThat(problems).isEmpty();
    }

    @Test
    void revertScriptsAreNeverOnFlywaysPath() throws Exception {
        assertThat(new PathMatchingResourcePatternResolver().getResources("classpath*:db/**/*revert*.sql")).isEmpty();
    }

    @Test
    void revertToolRunsTheScriptInsideItsOwnTransaction() {
        String sql = "-- note\nbegin;\ndrop table x;\nCOMMIT;\n";
        assertThat(FlywayRevertTool.transactionFree(sql)).doesNotContainIgnoringCase("begin;").doesNotContainIgnoringCase("commit;")
                .contains("drop table x;");
    }

    @Test
    void restoreNeverWritesIntoAnotherAppsSchema() {
        for (String ns : List.of("public", "portal", "PORTAL")) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> DbBackupTool.refuseForeignSchema(ns))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        DbBackupTool.refuseForeignSchema("logistics");
    }
}
