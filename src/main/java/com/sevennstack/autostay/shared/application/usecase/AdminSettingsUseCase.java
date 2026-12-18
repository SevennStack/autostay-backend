package com.sevennstack.autostay.shared.application.usecase;

import com.sevennstack.autostay.shared.application.model.AdminSetting;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.SystemConfigurationEntry;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.InvalidSystemConfigurationException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.repository.SystemConfigurationRepository;
import com.sevennstack.autostay.shared.domain.service.AuditUserContext;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lets administrators read, create, edit and deactivate the global system rules. */
@Service
@Transactional(readOnly = true)
public class AdminSettingsUseCase {
    /** The rules the system reads by name in pricing, billing, reservations and the room board. Without
     * one of them those flows fail, so they can be edited but never deactivated, and their group, unit and
     * range never change (the grace period must stay at 1 or more: pricing reads it as a positive integer). */
    private static final List<String> REQUIRED_KEYS = List.of(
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

    private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{2,99}$");
    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_GROUP_LENGTH = 60;
    private static final int MAX_UNIT_LENGTH = 20;
    private static final int MAX_DESCRIPTION_LENGTH = 255;
    /** Largest minimum or maximum a rule may declare; keeps every value far from INT overflow. */
    private static final int MAX_BOUND = 1_000_000;

    private final SystemConfigurationRepository configurationRepository;
    private final AuditUserContext auditUserContext;

    /** Creates the use case with its configuration persistence contract.
     *
     * @param configurationRepository global setting access
     * @param auditUserContext transaction-local audit actor context
     */
    public AdminSettingsUseCase(SystemConfigurationRepository configurationRepository,
            AuditUserContext auditUserContext) {
        this.configurationRepository = configurationRepository;
        this.auditUserContext = auditUserContext;
    }

    /** Lists the rules, active and inactive, in screen order, without modifying them.
     *
     * @param actor authenticated user
     * @return validated rules in display order
     */
    public List<AdminSetting> list(AuthenticatedUser actor) {
        requireAdministrator(actor);
        return loadRules();
    }

    /** Saves new values for the given rules and returns the complete updated list.
     *
     * <p>Everything is validated before the first write, so one bad value never leaves a partial update.
     *
     * @param actor authenticated user
     * @param changes new integer values by key; only the rules that change
     * @return all rules after the update, in display order
     * @throws ForbiddenException if the actor is not an administrator
     * @throws InvalidRequestException {@code invalid_request} for no changes, {@code unknown_setting}
     *         for a key that is not an active rule, {@code invalid_setting_value} for a value that is
     *         null, not an integer or outside the rule's range
     */
    @Transactional
    public List<AdminSetting> update(AuthenticatedUser actor, Map<String, BigDecimal> changes) {
        requireAdministrator(actor);
        if (changes == null || changes.isEmpty()) {
            throw new InvalidRequestException();
        }
        Map<String, SystemConfigurationEntry> activeRules = new HashMap<>();
        for (SystemConfigurationEntry rule : configurationRepository.findAll()) {
            if (rule.active()) {
                activeRules.put(rule.key(), rule);
            }
        }
        for (String key : changes.keySet()) {
            if (key == null || !activeRules.containsKey(key)) {
                throw new InvalidRequestException("unknown_setting");
            }
        }
        Map<String, String> valuesToStore = new LinkedHashMap<>();
        for (Map.Entry<String, BigDecimal> change : changes.entrySet()) {
            SystemConfigurationEntry rule = activeRules.get(change.getKey());
            valuesToStore.put(change.getKey(), validatedIntegerText(change.getValue(), rule.min(), rule.max()));
        }

        // Identify the administrator for the audit trigger, then write inside this transaction.
        auditUserContext.setCurrentUser(actor.userId());
        for (Map.Entry<String, String> value : valuesToStore.entrySet()) {
            if (!configurationRepository.updateValue(value.getKey(), value.getValue())) {
                throw new InvalidSystemConfigurationException(
                        "Required system configuration is missing: " + value.getKey());
            }
        }
        return loadRules();
    }

    /** Creates a rule. It is stored and listed, but nothing in the system reads it until code is written for it.
     *
     * @param actor authenticated user
     * @param key lowercase identifier, 3 to 100 characters of a-z, 0-9 and underscore, starting with a letter
     * @param name label shown to administrators
     * @param description optional help text
     * @param group section of the settings screen
     * @param unit unit of the value
     * @param min lowest allowed value
     * @param max highest allowed value
     * @param value initial value, between {@code min} and {@code max}
     * @return the created rule
     * @throws InvalidRequestException {@code invalid_request} for a malformed text field,
     *         {@code invalid_setting_range} for a bad range, {@code invalid_setting_value} for a value outside it
     * @throws ConflictException {@code setting_already_exists} when the key is taken
     */
    @Transactional
    public AdminSetting create(AuthenticatedUser actor, String key, String name, String description,
            String group, String unit, BigDecimal min, BigDecimal max, BigDecimal value) {
        requireAdministrator(actor);
        if (key == null || !KEY_PATTERN.matcher(key).matches()) {
            throw new InvalidRequestException();
        }
        String cleanName = requiredText(name, MAX_NAME_LENGTH);
        String cleanGroup = requiredText(group, MAX_GROUP_LENGTH);
        String cleanUnit = requiredText(unit, MAX_UNIT_LENGTH);
        String cleanDescription = optionalText(description, MAX_DESCRIPTION_LENGTH);
        int lowest = boundary(min);
        int highest = boundary(max);
        requireOrderedRange(lowest, highest);
        String valueText = validatedIntegerText(value, lowest, highest);

        auditUserContext.setCurrentUser(actor.userId());
        try {
            configurationRepository.insert(new SystemConfigurationEntry(key, valueText, cleanDescription,
                    cleanName, cleanGroup, cleanUnit, lowest, highest, null, true));
        } catch (DuplicateKeyException exception) {
            // The key is unique in V13; this also covers two administrators creating it at once.
            throw new ConflictException("setting_already_exists");
        }
        return settingOf(key);
    }

    /** Replaces a rule's name, description, group, unit and range; its value is not touched.
     *
     * <p>For the rules the system reads only the name and the description may change.
     *
     * @param actor authenticated user
     * @param key rule identifier
     * @return the updated rule
     * @throws ResourceNotFoundException {@code setting_not_found}
     * @throws ConflictException {@code setting_protected} when a protected field of a system rule changes
     * @throws InvalidRequestException {@code invalid_setting_value} when the current value would fall outside
     *         the new range
     */
    @Transactional
    public AdminSetting updateDetails(AuthenticatedUser actor, String key, String name, String description,
            String group, String unit, BigDecimal min, BigDecimal max) {
        requireAdministrator(actor);
        String cleanName = requiredText(name, MAX_NAME_LENGTH);
        String cleanGroup = requiredText(group, MAX_GROUP_LENGTH);
        String cleanUnit = requiredText(unit, MAX_UNIT_LENGTH);
        String cleanDescription = optionalText(description, MAX_DESCRIPTION_LENGTH);
        int lowest = boundary(min);
        int highest = boundary(max);
        requireOrderedRange(lowest, highest);

        SystemConfigurationEntry current = requireRule(key);
        if (isSystem(key)) {
            boolean protectedFieldChanged = !cleanGroup.equals(current.group()) || !cleanUnit.equals(current.unit())
                    || lowest != current.min() || highest != current.max();
            if (protectedFieldChanged) {
                throw new ConflictException("setting_protected");
            }
        } else {
            BigDecimal currentValue = parseValue(key, current.value(), false);
            if (currentValue.compareTo(BigDecimal.valueOf(lowest)) < 0
                    || currentValue.compareTo(BigDecimal.valueOf(highest)) > 0) {
                throw new InvalidRequestException("invalid_setting_value");
            }
        }

        auditUserContext.setCurrentUser(actor.userId());
        configurationRepository.updateDetails(key, cleanName, cleanDescription, cleanGroup, cleanUnit,
                lowest, highest);
        return settingOf(key);
    }

    /** Deactivates or reactivates a rule. A deactivated rule stays stored and in the audit log.
     *
     * @param actor authenticated user
     * @param key rule identifier
     * @param active requested state
     * @return the updated rule
     * @throws ResourceNotFoundException {@code setting_not_found}
     * @throws ConflictException {@code setting_protected} when deactivating a rule the system reads
     */
    @Transactional
    public AdminSetting setActive(AuthenticatedUser actor, String key, boolean active) {
        requireAdministrator(actor);
        requireRule(key);
        if (!active && isSystem(key)) {
            throw new ConflictException("setting_protected");
        }
        auditUserContext.setCurrentUser(actor.userId());
        configurationRepository.setActive(key, active);
        return settingOf(key);
    }

    /** Loads every rule and checks that the ones the system reads are present. */
    private List<AdminSetting> loadRules() {
        List<SystemConfigurationEntry> entries = configurationRepository.findAll();
        Set<String> present = new HashSet<>();
        for (SystemConfigurationEntry entry : entries) {
            present.add(entry.key());
        }
        for (String key : REQUIRED_KEYS) {
            if (!present.contains(key)) {
                throw new InvalidSystemConfigurationException("Required system configuration is missing: " + key);
            }
        }
        List<AdminSetting> settings = new ArrayList<>();
        for (SystemConfigurationEntry entry : entries) {
            settings.add(toSetting(entry));
        }
        return List.copyOf(settings);
    }

    /** Loads one rule after a write. */
    private AdminSetting settingOf(String key) {
        return toSetting(requireRule(key));
    }

    private SystemConfigurationEntry requireRule(String key) {
        if (key == null) {
            throw new ResourceNotFoundException("setting_not_found");
        }
        return configurationRepository.findByKey(key)
                .orElseThrow(() -> new ResourceNotFoundException("setting_not_found"));
    }

    private AdminSetting toSetting(SystemConfigurationEntry entry) {
        boolean system = isSystem(entry.key());
        if (system && (entry.value() == null || entry.value().isBlank())) {
            throw new InvalidSystemConfigurationException(
                    "Required system configuration is missing: " + entry.key());
        }
        return new AdminSetting(entry.key(), parseValue(entry.key(), entry.value(), system),
                normalizedDescription(entry.description()), entry.name(), entry.group(), entry.unit(),
                entry.min(), entry.max(), entry.reference(), entry.active(), system);
    }

    private static boolean isSystem(String key) {
        return REQUIRED_KEYS.contains(key);
    }

    /** Treats a missing or blank description as absent; the description is optional help text. */
    private String normalizedDescription(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        return description.strip();
    }

    /** Parses a stored value. The rules the system reads keep their strict range, the others only need an integer. */
    private BigDecimal parseValue(String key, String value, boolean system) {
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
        if (!system) {
            return parsedValue;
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

    /** Checks an incoming value against a range and returns it as the integer text to store. */
    private String validatedIntegerText(BigDecimal value, int min, int max) {
        // Compare before converting so absurdly large numbers are rejected cheaply.
        if (value == null || value.stripTrailingZeros().scale() > 0
                || value.compareTo(BigDecimal.valueOf(min)) < 0
                || value.compareTo(BigDecimal.valueOf(max)) > 0) {
            throw new InvalidRequestException("invalid_setting_value");
        }
        return value.toBigInteger().toString();
    }

    /** Converts a declared minimum or maximum to an int, or rejects it as an invalid range. */
    private int boundary(BigDecimal value) {
        if (value == null || value.stripTrailingZeros().scale() > 0
                || value.signum() < 0 || value.compareTo(BigDecimal.valueOf(MAX_BOUND)) > 0) {
            throw new InvalidRequestException("invalid_setting_range");
        }
        return value.intValueExact();
    }

    private void requireOrderedRange(int min, int max) {
        if (min > max) {
            throw new InvalidRequestException("invalid_setting_range");
        }
    }

    private String requiredText(String text, int maxLength) {
        if (text == null || text.isBlank() || text.strip().length() > maxLength) {
            throw new InvalidRequestException();
        }
        return text.strip();
    }

    private String optionalText(String text, int maxLength) {
        if (text == null || text.isBlank()) {
            return null;
        }
        if (text.strip().length() > maxLength) {
            throw new InvalidRequestException();
        }
        return text.strip();
    }

    /** Restricts access to administrators. */
    private void requireAdministrator(AuthenticatedUser actor) {
        if (actor == null || actor.userId() < 1 || actor.role() != Role.ADMINISTRATOR) {
            throw new ForbiddenException();
        }
    }
}
