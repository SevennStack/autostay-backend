package com.sevennstack.autostay.shared.infrastructure;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Upgrades a database that is already at V25 (the state of an existing installation) to the latest
 * migration and checks that V26 (rules, descriptions, audit) keeps its data. Uses its own throwaway container, outside the Spring context.
 */
class SystemConfigurationRulesUpgradeTests {

    private static Flyway flyway(PostgreSQLContainer postgres, String target) {
        return Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .target(target)
                .load();
    }

    private static String scalar(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(sql)) {
            assertThat(result.next()).isTrue();
            return result.getString(1);
        }
    }

    /** Runs a statement that should violate a constraint; true when the database rejected it. */
    private static boolean rejected(Statement statement, String sql) {
        try {
            statement.executeUpdate(sql);
            return false;
        } catch (SQLException expected) {
            return true;
        }
    }

    @Test
    void anExistingV25DatabaseKeepsItsConfigurationWhenTheSettingsMigrationsRun() throws Exception {
        try (PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:18.7"))) {
            postgres.start();

            flyway(postgres, "25").migrate();
            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                    Statement statement = connection.createStatement()) {
                // Before V26 there is no description column.
                assertThat(scalar(connection, """
                        SELECT COUNT(*) FROM information_schema.columns
                        WHERE table_name = 'system_configuration' AND column_name = 'description'
                        """)).isEqualTo("0");
                // An administrator already changed a value and somebody added a setting by hand.
                statement.executeUpdate(
                        "UPDATE system_configuration SET configuration_value = '25' WHERE configuration_key = 'shift_alert_minutes'");
                statement.executeUpdate(
                        "INSERT INTO system_configuration (configuration_key, configuration_value) VALUES ('custom_setting', '7')");

                var upgraded = flyway(postgres, "latest").migrate();
                assertThat(upgraded.success).isTrue();
                assertThat(upgraded.migrations).extracting(migration -> migration.version)
                        .as("V26 runs on a V25 database").contains("26");

                // Existing values and the hand-made setting are untouched.
                assertThat(scalar(connection,
                        "SELECT configuration_value FROM system_configuration WHERE configuration_key = 'shift_alert_minutes'"))
                        .isEqualTo("25");
                assertThat(scalar(connection,
                        "SELECT configuration_value FROM system_configuration WHERE configuration_key = 'custom_setting'"))
                        .isEqualTo("7");
                assertThat(scalar(connection, "SELECT COUNT(*) FROM system_configuration")).isEqualTo("8");
                // Known settings got their description; the unknown one has none.
                assertThat(scalar(connection, """
                        SELECT description FROM system_configuration WHERE configuration_key = 'shift_alert_minutes'
                        """)).isEqualTo("Minutos antes del fin del turno en que la habitación se marca en el tablero.");
                assertThat(scalar(connection,
                        "SELECT COUNT(*) FROM system_configuration WHERE description IS NULL")).isEqualTo("1");
                assertThat(scalar(connection, """
                        SELECT CASE WHEN description IS NULL THEN 'none' ELSE 'set' END
                        FROM system_configuration WHERE configuration_key = 'custom_setting'
                        """)).isEqualTo("none");
                // The seven rules got the name, group, unit, range, reference and order the screen had fixed...
                assertThat(scalar(connection, "SELECT COUNT(*) FROM system_configuration WHERE name IS NOT NULL"))
                        .isEqualTo("7");
                assertThat(scalar(connection, """
                        SELECT name || '|' || group_name || '|' || unit || '|' || min_value || '|' || max_value
                               || '|' || reference || '|' || sort_order || '|' || active
                        FROM system_configuration WHERE configuration_key = 'shift_alert_minutes'
                        """)).isEqualTo("Aviso de turno por vencer|Tablero|min|1|120|Módulo 3|70|true");
                assertThat(scalar(connection, """
                        SELECT string_agg(configuration_key, ',' ORDER BY sort_order) FROM system_configuration
                        WHERE name IS NOT NULL
                        """)).isEqualTo("pricing_grace_period_minutes,pricing_overtime_interval_minutes,"
                        + "reservation_deposit_percentage,reservation_no_show_grace_period_minutes,"
                        + "monthly_visit_discount_min_visits,monthly_visit_discount_percentage,shift_alert_minutes");
                // ...and the setting added by hand is not a managed rule, so it is not listed.
                assertThat(scalar(connection, """
                        SELECT CASE WHEN name IS NULL THEN 'unmanaged' ELSE 'rule' END
                        FROM system_configuration WHERE configuration_key = 'custom_setting'
                        """)).isEqualTo("unmanaged");
                // A named row must be complete and have min <= max.
                assertThat(rejected(statement, """
                        INSERT INTO system_configuration (configuration_key, configuration_value, name)
                        VALUES ('incomplete_rule', '1', 'Incomplete')""")).isTrue();
                assertThat(rejected(statement, """
                        INSERT INTO system_configuration (configuration_key, configuration_value, name, group_name, unit,
                            min_value, max_value) VALUES ('backwards_rule', '1', 'Backwards', 'G', 'u', 10, 1)""")).isTrue();

                // Audit: changes made before the migration, and its own fill-in, are not in the audit log; changes made after are.
                assertThat(scalar(connection, "SELECT COUNT(*) FROM audit_log WHERE table_name = 'system_configuration'"))
                        .isEqualTo("0");
                statement.executeUpdate(
                        "UPDATE system_configuration SET configuration_value = '30' WHERE configuration_key = 'shift_alert_minutes'");
                statement.executeUpdate(
                        "UPDATE system_configuration SET configuration_value = '30' WHERE configuration_key = 'shift_alert_minutes'");
                assertThat(scalar(connection, """
                        SELECT (old_values->>'configuration_value') || '>' || (new_values->>'configuration_value')
                        FROM audit_log WHERE table_name = 'system_configuration'
                        """)).isEqualTo("25>30");
                assertThat(scalar(connection, "SELECT COUNT(*) FROM audit_log WHERE table_name = 'system_configuration'"))
                        .as("the second UPDATE changed nothing, so it is not logged").isEqualTo("1");
                // A bare key and value (how the older tests insert) is still accepted.
                assertThat(rejected(statement, """
                        INSERT INTO system_configuration (configuration_key, configuration_value)
                        VALUES ('bare_setting', '1')""")).isFalse();
                // Nothing pending: running migrate again is a no-op.
                assertThat(flyway(postgres, "latest").migrate().migrationsExecuted).isZero();
            }
        }
    }
}
