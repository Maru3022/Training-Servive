package com.example.training_service.database;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class RefreshTokenMigrationPostgresTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("training_auth_test")
                    .withUsername("fitflow")
                    .withPassword("migration-test-only");

    @Test
    @Timeout(90)
    void v5CreatesIndexedRefreshTokenStoreWithUserCascadeAndUniqueJti() throws Exception {
        try (Connection connection = POSTGRES.createConnection("");
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE users (
                        id UUID PRIMARY KEY,
                        username VARCHAR(64) NOT NULL UNIQUE
                    )
                    """);
        }

        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("4")
                .target("5")
                .load()
                .migrate();

        UUID userId = UUID.randomUUID();
        try (Connection connection = POSTGRES.createConnection("");
             PreparedStatement insertUser = connection.prepareStatement(
                     "INSERT INTO users(id, username) VALUES (?, ?)")) {
            insertUser.setObject(1, userId);
            insertUser.setString(2, "migration-user");
            insertUser.executeUpdate();

            try (PreparedStatement insertToken = connection.prepareStatement("""
                    INSERT INTO refresh_tokens
                    (id, jti, user_id, token_hash, expires_at, created_at)
                    VALUES (?, ?, ?, ?, NOW() + INTERVAL '1 hour', NOW())
                    """)) {
                insertToken.setObject(1, UUID.randomUUID());
                insertToken.setString(2, "unique-jti");
                insertToken.setObject(3, userId);
                insertToken.setString(4, "a".repeat(64));
                assertEquals(1, insertToken.executeUpdate());
            }

            try (PreparedStatement duplicate = connection.prepareStatement("""
                    INSERT INTO refresh_tokens
                    (id, jti, user_id, token_hash, expires_at, created_at)
                    VALUES (?, ?, ?, ?, NOW() + INTERVAL '1 hour', NOW())
                    """)) {
                duplicate.setObject(1, UUID.randomUUID());
                duplicate.setString(2, "unique-jti");
                duplicate.setObject(3, userId);
                duplicate.setString(4, "b".repeat(64));
                assertThrows(SQLException.class, duplicate::executeUpdate);
            }

            try (Statement verify = connection.createStatement();
                 ResultSet indexes = verify.executeQuery("""
                         SELECT indexname FROM pg_indexes
                         WHERE tablename = 'refresh_tokens'
                         """)) {
                java.util.Set<String> names = new java.util.HashSet<>();
                while (indexes.next()) {
                    names.add(indexes.getString(1));
                }
                assertTrue(names.contains("idx_refresh_tokens_user_id"));
                assertTrue(names.contains("idx_refresh_tokens_expires_at"));
            }

            try (PreparedStatement deleteUser = connection.prepareStatement("DELETE FROM users WHERE id = ?")) {
                deleteUser.setObject(1, userId);
                assertEquals(1, deleteUser.executeUpdate());
            }

            try (Statement verify = connection.createStatement();
                 ResultSet remaining = verify.executeQuery("SELECT COUNT(*) FROM refresh_tokens")) {
                assertTrue(remaining.next());
                assertEquals(0, remaining.getInt(1));
            }
        }
    }
}
