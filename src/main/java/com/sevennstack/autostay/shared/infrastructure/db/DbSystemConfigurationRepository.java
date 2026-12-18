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

/** Reads global configuration values from PostgreSQL. */
@Repository
public class DbSystemConfigurationRepository implements SystemConfigurationRepository {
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
        return jdbcTemplate.query("""
                SELECT configuration_key, configuration_value
                FROM system_configuration
                ORDER BY configuration_key
                """, CONFIGURATION_ENTRY_MAPPER);
    }

    private static final RowMapper<SystemConfigurationEntry> CONFIGURATION_ENTRY_MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public SystemConfigurationEntry mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new SystemConfigurationEntry(row.getString("configuration_key"),
                    row.getString("configuration_value"));
        }
    };
}