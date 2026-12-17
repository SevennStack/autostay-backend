package com.sevennstack.autostay.shared.domain.service;

import java.math.BigDecimal;

/** Defines typed access to validated global system settings. */
public interface SystemConfigurationReader {
    /** Reads a required positive integer setting.
     *
     * @param key unique configuration key
     * @return positive integer value
     */
    int requirePositiveInteger(String key);

    /** Reads a required percentage from zero through one hundred.
     *
     * @param key unique configuration key
     * @return validated percentage value
     */
    BigDecimal requirePercentage(String key);
}