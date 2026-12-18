package com.sevennstack.autostay.shared.application.usecase;

import com.sevennstack.autostay.shared.application.model.AdminSetting;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.SystemConfigurationEntry;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidSystemConfigurationException;
import com.sevennstack.autostay.shared.domain.repository.SystemConfigurationRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Provides administrators with validated global system settings. */
@Service
@Transactional(readOnly = true)
public class AdminSettingsUseCase {
    private static final List<String> KNOWN_KEYS = List.of(
            "monthly_visit_discount_min_visits",
            "monthly_visit_discount_percentage",
            "pricing_grace_period_minutes",
            "pricing_overtime_interval_minutes",
            "reservation_deposit_percentage",
            "reservation_no_show_grace_period_minutes",
            "shift_alert_minutes");
    private static final Set<String> PERCENTAGE_KEYS = Set.of(
            "monthly_visit_discount_percentage", "reservation_deposit_percentage");
    private static final BigDecimal MAX_PERCENTAGE = BigDecimal.valueOf(100);

    private final SystemConfigurationRepository configurationRepository;

    /** Creates the use case with its configuration persistence contract.
     *
     * @param configurationRepository global setting access
     */
    public AdminSettingsUseCase(SystemConfigurationRepository configurationRepository) {
        this.configurationRepository = configurationRepository;
    }

    /** Lists known system settings for administrators without modifying them.
     *
     * @param actor authenticated user
     * @return validated settings in stable key order
     */
    public List<AdminSetting> list(AuthenticatedUser actor) {
        requireAdministrator(actor);
        Map<String, String> configuredValues = configuredValues();
        List<AdminSetting> settings = new ArrayList<>();
        for (String key : KNOWN_KEYS) {
            String value = configuredValues.get(key);
            if (value == null || value.isBlank()) {
                throw new InvalidSystemConfigurationException(
                        "Required system configuration is missing: " + key);
            }
            settings.add(new AdminSetting(key, parseValue(key, value)));
        }
        return List.copyOf(settings);
    }

    /** Reads persisted entries into a lookup map for the known settings. */
    private Map<String, String> configuredValues() {
        Map<String, String> configuredValues = new HashMap<>();
        for (SystemConfigurationEntry entry : configurationRepository.findAll()) {
            if (KNOWN_KEYS.contains(entry.key())) {
                configuredValues.put(entry.key(), entry.value());
            }
        }
        return configuredValues;
    }

    /** Parses and validates a known numeric setting according to its configured type. */
    private BigDecimal parseValue(String key, String value) {
        BigDecimal parsedValue;
        try {
            parsedValue = new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw new InvalidSystemConfigurationException(
                    "System configuration is not numeric: " + key, exception);
        }

        if (parsedValue.stripTrailingZeros().scale() > 0) {
            throw new InvalidSystemConfigurationException(
                    "System configuration must be an integer: " + key);
        }
        if (PERCENTAGE_KEYS.contains(key)) {
            if (parsedValue.signum() < 0 || parsedValue.compareTo(MAX_PERCENTAGE) > 0) {
                throw new InvalidSystemConfigurationException(
                        "System configuration percentage is outside the allowed range: " + key);
            }
            return parsedValue;
        }

        if (parsedValue.signum() <= 0) {
            throw new InvalidSystemConfigurationException(
                    "System configuration must be a positive integer: " + key);
        }
        return parsedValue;
    }

    /** Restricts access to administrators. */
    private void requireAdministrator(AuthenticatedUser actor) {
        if (actor == null || actor.userId() < 1 || actor.role() != Role.ADMINISTRATOR) {
            throw new ForbiddenException();
        }
    }
}