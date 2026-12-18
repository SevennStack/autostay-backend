package com.sevennstack.autostay.shared.infrastructure.db;

import com.sevennstack.autostay.shared.domain.dto.SystemConfigurationEntry;
import com.sevennstack.autostay.shared.domain.repository.SystemConfigurationRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Reads and writes global configuration values and their rule metadata in PostgreSQL. */
@Repository
public class DbSystemConfigurationRepository implements SystemConfigurationRepository {
    private static final String RULE_COLUMNS = """
            configuration_key, configuration_value, description, name, group_name, unit,
            min_value, max_value, reference, active""";

    private final JdbcTemplate jdbcTemplate;

    /** Creates the repository with the configured JDBC template.
     *
     * @param jdbcTemplate database access helper
     */
    public DbSystemConfigurationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Finds a global setting by its unique key.
     *
     * @param key unique configuration key
     * @return configured value, or empty when absent
     */
    @Override
    public Optional<String> findValue(String key) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT configuration_value FROM system_configuration WHERE configuration_key = ?", key);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Object value = rows.get(0).get("configuration_value");
        if (value == null) {
            return Optional.empty();
        }
        return Optional.of(value.toString());
    }

    /** {@inheritDoc} */
    @Override
    public List<SystemConfigurationEntry> findAll() {
        return jdbcTemplate.query("SELECT " + RULE_COLUMNS + """

                FROM system_configuration
                WHERE name IS NOT NULL
                ORDER BY sort_order, id
                """, RULE_MAPPER);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<SystemConfigurationEntry> findByKey(String key) {
        return jdbcTemplate.query("SELECT " + RULE_COLUMNS + """

                FROM system_configuration
                WHERE configuration_key = ? AND name IS NOT NULL
                """, RULE_MAPPER, key).stream().findFirst();
    }

    /** {@inheritDoc} */
    @Override
    public void insert(SystemConfigurationEntry rule) {
        jdbcTemplate.update("""
                INSERT INTO system_configuration (configuration_key, configuration_value, description, name,
                    group_name, unit, min_value, max_value, sort_order)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, (SELECT COALESCE(MAX(sort_order), 0) + 10 FROM system_configuration))
                """, rule.key(), rule.value(), rule.description(), rule.name(), rule.group(), rule.unit(),
                rule.min(), rule.max());
    }

    /** {@inheritDoc} */
    @Override
    public boolean updateValue(String key, String value) {
        return jdbcTemplate.update(
                "UPDATE system_configuration SET configuration_value = ? WHERE configuration_key = ?",
                value, key) == 1;
    }

    /** {@inheritDoc} */
    @Override
    public boolean updateDetails(String key, String name, String description, String group, String unit,
            int min, int max) {
        return jdbcTemplate.update("""
                UPDATE system_configuration
                SET name = ?, description = ?, group_name = ?, unit = ?, min_value = ?, max_value = ?
                WHERE configuration_key = ? AND name IS NOT NULL
                """, name, description, group, unit, min, max, key) == 1;
    }

    /** {@inheritDoc} */
    @Override
    public boolean setActive(String key, boolean active) {
        return jdbcTemplate.update(
                "UPDATE system_configuration SET active = ? WHERE configuration_key = ? AND name IS NOT NULL",
                active, key) == 1;
    }

    private static final RowMapper<SystemConfigurationEntry> RULE_MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public SystemConfigurationEntry mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new SystemConfigurationEntry(row.getString("configuration_key"),
                    row.getString("configuration_value"), row.getString("description"), row.getString("name"),
                    row.getString("group_name"), row.getString("unit"),
                    row.getObject("min_value", Integer.class), row.getObject("max_value", Integer.class),
                    row.getString("reference"), row.getBoolean("active"));
        }
    };
}
