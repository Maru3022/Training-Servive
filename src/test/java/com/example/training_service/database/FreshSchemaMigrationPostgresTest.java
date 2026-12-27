package com.example.training_service.database;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class FreshSchemaMigrationPostgresTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("training_fresh_schema_test")
                    .withUsername("fitflow")
                    .withPassword("fresh-schema-test-only");

    @Test
    @Timeout(90)
    void allMigrationsApplyToAnEmptyPostgresDatabase() throws Exception {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();

        try (Connection connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {

            Set<String> tables = new HashSet<>();
            try (ResultSet result = statement.executeQuery("""
                    SELECT table_name
                    FROM information_schema.tables
                    WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
                    """)) {
                while (result.next()) {
                    tables.add(result.getString(1));
                }
            }

            assertTrue(tables.containsAll(Set.of(
                    "users",
                    "trainings",
                    "exercises",
                    "exercise_sets",
                    "training_cabinets",
                    "refresh_tokens",
                    "flyway_schema_history"
            )), () -> "Missing tables after fresh migration: " + tables);

            Set<String> userColumns = new HashSet<>();
            try (ResultSet result = statement.executeQuery("""
                    SELECT column_name
                    FROM information_schema.columns
                    WHERE table_schema = 'public' AND table_name = 'users'
                    """)) {
                while (result.next()) {
                    userColumns.add(result.getString(1));
                }
            }

            assertTrue(userColumns.containsAll(Set.of(
                    "id", "username", "email", "full_name", "role",
                    "password_hash", "description", "birth_date",
                    "avatar_data", "avatar_content_type", "created_at",
                    "updated_at", "active"
            )), () -> "Missing users columns after V0-V5: " + userColumns);

            try (ResultSet result = statement.executeQuery("""
                    SELECT column_name
                    FROM information_schema.columns
                    WHERE table_schema = 'public' AND table_name = 'trainings'
                    """)) {
                Set<String> trainingColumns = new HashSet<>();
                while (result.next()) {
                    trainingColumns.add(result.getString(1));
                }
                assertTrue(trainingColumns.containsAll(Set.of(
                        "id", "training_name", "training_date", "user_id",
                        "training_status", "duration_minutes", "created_at", "updated_at"
                )), () -> "Missing trainings columns after V0-V5: " + trainingColumns);
            }

            try (ResultSet result = statement.executeQuery("""
                    SELECT COUNT(*)
                    FROM flyway_schema_history
                    WHERE success = TRUE AND version IS NOT NULL
                    """)) {
                assertTrue(result.next());
                assertEquals(6, result.getInt(1), "V0, V1, V2, V2.5, V3 and V5 must be applied");
            }
        }
    }
}
