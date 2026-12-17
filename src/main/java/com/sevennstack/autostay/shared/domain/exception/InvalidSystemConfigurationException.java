package com.sevennstack.autostay.shared.domain.exception;

/** Indicates that a required global system setting is missing or invalid. */
public class InvalidSystemConfigurationException extends RuntimeException {
    /** Creates an exception for a missing or invalid setting.
     *
     * @param message explanation of the configuration problem
     */
    public InvalidSystemConfigurationException(String message) {
        super(message);
    }

    /** Creates an exception for a setting that cannot be parsed.
     *
     * @param message explanation of the configuration problem
     * @param cause parsing failure
     */
    public InvalidSystemConfigurationException(String message, Throwable cause) {
        super(message, cause);
    }
}