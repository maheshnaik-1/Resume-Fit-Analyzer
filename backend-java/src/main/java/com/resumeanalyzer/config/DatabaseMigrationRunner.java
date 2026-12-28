package com.resumeanalyzer.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/**
 * Lightweight, SQLite-safe versioned SQL migration runner for projects with
 * spring.jpa.hibernate.ddl-auto=none. Uses TransactionTemplate directly so
 * migration DDL/DML and schema_migrations recording always execute atomically
 * within one real transaction (avoiding Spring self-invocation @Transactional bypass).
 */
@Component
@Order(1)
public class DatabaseMigrationRunner {

    private static final Logger logger = LoggerFactory.getLogger(DatabaseMigrationRunner.class);

    public record Migration(String version, String description, String classpathLocation) {}

    private static final List<Migration> MIGRATIONS = List.of(
            new Migration(
                    "V1",
                    "Create refresh_tokens table and indexes",
                    "db/migration/V1__create_refresh_tokens.sql"
            ),
            new Migration(
                    "V2",
                    "Add nullable history_id and notification indexes",
                    "db/migration/V2__add_notification_history_id_and_indexes.sql"
            ),
            new Migration(
                    "V3",
                    "Add persistent token_version column to users",
                    "db/migration/V3__add_user_token_version.sql"
            )
    );

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    public DatabaseMigrationRunner(JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @PostConstruct
    public void runMigrations() {
        ensureSchemaMigrationsTable();
        for (Migration migration : MIGRATIONS) {
            if (!isMigrationApplied(migration.version())) {
                String sql = readScript(migration.classpathLocation());
                applyMigrationSql(migration.version(), migration.description(), sql);
            }
        }
    }

    public void ensureSchemaMigrationsTable() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS schema_migrations (
                    version     TEXT PRIMARY KEY,
                    description TEXT NOT NULL,
                    applied_at  TEXT NOT NULL
                )
                """);
    }

    public boolean isMigrationApplied(String version) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM schema_migrations WHERE version = ?",
                Integer.class,
                version
        );
        return count != null && count > 0;
    }

    /**
     * Executes all statements in {@code sql} and records {@code version} inside a single
     * TransactionTemplate boundary. Any exception rolls back every statement and the version row.
     */
    public void applyMigrationSql(String version, String description, String sql) {
        transactionTemplate.executeWithoutResult(status -> {
            for (String statement : splitSqlStatements(sql)) {
                jdbcTemplate.execute(statement);
            }
            jdbcTemplate.update(
                    "INSERT INTO schema_migrations (version, description, applied_at) VALUES (?, ?, ?)",
                    version,
                    description,
                    Instant.now().toString()
            );
        });
        logger.info("Applied database migration {} - {}", version, description);
    }

    private String readScript(String location) {
        ClassPathResource resource = new ClassPathResource(location);
        try {
            return resource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to read migration script: " + location, ex);
        }
    }

    private List<String> splitSqlStatements(String script) {
        StringBuilder cleaned = new StringBuilder();
        for (String line : script.split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.startsWith("--")) {
                cleaned.append(line).append('\n');
            }
        }
        return Arrays.stream(cleaned.toString().split(";"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
