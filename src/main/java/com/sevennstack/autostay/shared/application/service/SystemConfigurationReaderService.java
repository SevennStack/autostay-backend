package com.sevennstack.autostay.shared.application.service;

import com.sevennstack.autostay.shared.domain.exception.InvalidSystemConfigurationException;
import com.sevennstack.autostay.shared.domain.repository.SystemConfigurationRepository;
import com.sevennstack.autostay.shared.domain.service.SystemConfigurationReader;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Reads and validates typed values from global system configuration. */
@Service
public class SystemConfigurationReaderService implements SystemConfigurationReader {
    private static final BigDecimal MAX_PERCENTAGE = BigDecimal.valueOf(100);

    private final SystemConfigurationRepository configurationRepository;

    /** Creates the reader with its persistence contract.
     *
     * @param configurationRepository global configuration persistence
     */
    public SystemConfigurationReaderService(SystemConfigurationRepository configurationRepository) {
        this.configurationRepository = configurationRepository;
    }

    /** Reads and validates a positive integer setting.
     *
     * @param key unique configuration key
     * @return positive integer value
     */
    @Override
    public int requirePositiveInteger(String key) {
        String value = requireValue(key);
        int parsedValue;
        try {
            parsedValue = Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw new InvalidSystemConfigurationException(
                    "System configuration is not a valid integer: " + key, exception);
        }
        if (parsedValue <= 0) {
            throw new InvalidSystemConfigurationException(
                    "System configuration must be a positive integer: " + key);
        }
        return parsedValue;
    }

    /** Reads and validates a percentage setting.
     *
     * @param key unique configuration key
     * @return percentage between zero and one hundred
     */
    @Override
    public BigDecimal requirePercentage(String key) {
        String value = requireValue(key);
        BigDecimal parsedValue;
        try {
            parsedValue = new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw new InvalidSystemConfigurationException(
                    "System configuration is not a valid percentage: " + key, exception);
        }
        if (parsedValue.signum() < 0 || parsedValue.compareTo(MAX_PERCENTAGE) > 0) {
            throw new InvalidSystemConfigurationException(
                    "System configuration percentage is outside the allowed range: " + key);
        }
        return parsedValue;
    }

    /** Loads a required non-blank setting value.
     *
     * @param key unique configuration key
     * @return configured text value
     */
    private String requireValue(String key) {
        Optional<String> configuredValue = configurationRepository.findValue(key);
        if (configuredValue.isEmpty() || configuredValue.get().isBlank()) {
            throw new InvalidSystemConfigurationException("Required system configuration is missing: " + key);
        }
        return configuredValue.get();
    }
}