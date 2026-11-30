package com.nmin.Identity_service.infrastructure.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The new migrations avoid Postgres-only syntax, so they also run on H2 (PostgreSQL mode).
 * Flyway itself is off in the test profile; here the SQL files are executed directly.
 */
class RefreshTokenMigrationTest {

    @Test
    void newMigrations_runOnH2_andEnforceUniqueHashAndUserForeignKey() {
        var dataSource = new DriverManagerDataSource("jdbc:h2:mem:migration_" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE users (user_id UUID PRIMARY KEY, username VARCHAR(50))");
        UUID userId = UUID.randomUUID();
        jdbc.update("INSERT INTO users (user_id, username) VALUES (?, 'u')", userId);

        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/V20261130000000__create_refresh_tokens.sql"),
                new ClassPathResource("db/migration/V20261130000100__add_users_token_version.sql")).execute(dataSource);

        assertThat(jdbc.queryForObject("SELECT token_version FROM users WHERE user_id = ?", Long.class, userId)).isZero();

        String insert = "INSERT INTO refresh_tokens (id, user_id, token_hash, family_id, expires_at) "
                + "VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)";
        jdbc.update(insert, UUID.randomUUID(), userId, "h".repeat(64), UUID.randomUUID());
        assertThatThrownBy(() -> jdbc.update(insert, UUID.randomUUID(), userId, "h".repeat(64), UUID.randomUUID()))
                .as("token_hash is UNIQUE").isInstanceOf(Exception.class);
        assertThatThrownBy(() -> jdbc.update(insert, UUID.randomUUID(), UUID.randomUUID(), "x".repeat(64), UUID.randomUUID()))
                .as("user_id references users").isInstanceOf(Exception.class);
    }
}
