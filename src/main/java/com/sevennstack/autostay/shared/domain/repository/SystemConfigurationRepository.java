package com.sevennstack.autostay.shared.domain.repository;

import com.sevennstack.autostay.shared.domain.dto.SystemConfigurationEntry;
import java.util.List;
import java.util.Optional;

/** Defines access to global system configuration values and their rule metadata. */
public interface SystemConfigurationRepository {
    /** Finds the configured value for a global key.
     *
     * @param key unique configuration key
     * @return the configured text value, or empty when the key is absent
     */
    Optional<String> findValue(String key);

    /** Lists the managed rules, active and inactive, in screen order. A row without a name is not a rule.
     *
     * @return rules ordered by display order
     */
    List<SystemConfigurationEntry> findAll();

    /** Finds one managed rule.
     *
     * @param key unique configuration key
     * @return the rule, or empty when the key is absent or the row is not a managed rule
     */
    Optional<SystemConfigurationEntry> findByKey(String key);

    /** Adds a rule after the last one in screen order.
     *
     * @param rule rule to store; its {@code active} flag is ignored (a new rule is active)
     * @throws org.springframework.dao.DuplicateKeyException when the key already exists
     */
    void insert(SystemConfigurationEntry rule);

    /** Replaces the stored value of an existing global setting.
     *
     * @param key unique configuration key
     * @param value new text value
     * @return {@code true} when the setting exists and was updated, {@code false} when the key is absent
     */
    boolean updateValue(String key, String value);

    /** Replaces the descriptive fields and the range of an existing rule; the value is not touched.
     *
     * @return {@code true} when the rule exists and was updated
     */
    boolean updateDetails(String key, String name, String description, String group, String unit, int min, int max);

    /** Activates or deactivates a rule.
     *
     * @return {@code true} when the rule exists and was updated
     */
    boolean setActive(String key, boolean active);
}
