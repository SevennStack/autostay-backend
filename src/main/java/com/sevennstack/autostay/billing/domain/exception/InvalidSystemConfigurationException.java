package com.sevennstack.autostay.billing.domain.exception;

/** Indicates that a required global business setting is missing or invalid. */
public class InvalidSystemConfigurationException extends RuntimeException {
    /** Creates an exception for a missing or invalid setting.
     *
     * @param message explanation of the configuration problem
     */
    public InvalidSystemConfigurationException(String message) {
        super(message);
    }

    /** Creates an exception for a setting that could not be parsed or validated.
     *
     * @param message explanation of the configuration problem
     * @param cause parsing or validation failure
     */
    public InvalidSystemConfigurationException(String message, Throwable cause) {
        super(message, cause);
    }
}