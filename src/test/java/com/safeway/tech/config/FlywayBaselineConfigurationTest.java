package com.safeway.tech.config;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.sql.Connection;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FlywayBaselineConfigurationTest {

    @Test
    void baselinesExistingSchemaWhenHistoryHasNoAppliedMigrations() throws Exception {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:flyway-baseline-test;DB_CLOSE_DELAY=-1",
                "sa",
                "");
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:empty-migrations")
                .baselineVersion("1.0.0")
                .load();
        flyway.migrate();

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE legacy_user (id INT PRIMARY KEY)");
        }

        new FlywayBaselineConfiguration().flywayMigrationStrategy().migrate(flyway);

        assertEquals("1.0.0", flyway.info().current().getVersion().getVersion());
    }

    @Test
    void appliesAllMigrationsIncludingAlphanumericAddressNumber() throws Exception {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:flyway-full-migrations-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
                "sa",
                "");
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db.migration")
                .load();

        flyway.migrate();

        assertEquals("1.0.10", flyway.info().current().getVersion().getVersion());

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(
                    "INSERT INTO users (id, active, created_at, updated_at, name, email, password_hash, role, "
                            + "primary_phone_number, pix_key) VALUES "
                            + "('00000000-0000-0000-0000-000000000001', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, "
                            + "'Motorista Teste', 'motorista@safeway.com', 'hash', 'DRIVER', '11999999999', "
                            + "'motorista@safeway.com')");
            statement.execute(
                    "INSERT INTO user_push_tokens (id, active, created_at, updated_at, user_id, token, platform) VALUES "
                            + "('44444444-4444-4444-4444-444444444444', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, "
                            + "'00000000-0000-0000-0000-000000000001', 'ExponentPushToken[test-token]', 'android')");
            statement.execute(
                    "INSERT INTO refresh_tokens (id, active, created_at, updated_at, user_id, token_hash, expires_at) "
                            + "VALUES ('55555555-5555-5555-5555-555555555555', TRUE, CURRENT_TIMESTAMP, "
                            + "CURRENT_TIMESTAMP, '00000000-0000-0000-0000-000000000001', "
                            + "'0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef', CURRENT_TIMESTAMP)");
            statement.execute(
                    "INSERT INTO addresses (id, active, created_at, updated_at, street, number, neighborhood, city, "
                            + "federal_unit, zip_code, type, principal) VALUES "
                            + "('11111111-1111-1111-1111-111111111111', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, "
                            + "'Rua das Flores', 'S/N', 'Centro', 'São Paulo', 'SP', '01001-000', 'RESIDENTIAL', TRUE)");
            statement.execute(
                    "INSERT INTO outbox_events (id, aggregate_type, aggregate_id, event_type, exchange_name, "
                            + "routing_key, payload, status, attempts, next_attempt_at, created_at) VALUES "
                            + "('22222222-2222-2222-2222-222222222222', 'STUDENT', "
                            + "'33333333-3333-3333-3333-333333333333', 'ALUNO_CRIADO', 'aluno.exchange', "
                            + "'aluno.criado', '{}', 'PENDING', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
        }
    }
}
