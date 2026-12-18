package com.sevennstack.autostay.shared.domain.repository;

import com.sevennstack.autostay.shared.domain.dto.SystemConfigurationEntry;
import java.util.List;
import java.util.Optional;

/** Defines access to global system configuration values. */
public interface SystemConfigurationRepository {
    /** Finds the configured value for a global key.
     *
     * @param key unique configuration key
     * @return the configured text value, or empty when the key is absent
     */
    Optional<String> findValue(String key);

    /** Lists all global configuration entries for administrative read views.
     *
     * @return configured key/value pairs
     */
    List<SystemConfigurationEntry> findAll();
}