package com.sevennstack.autostay.billing.infrastructure.service;

import com.sevennstack.autostay.billing.domain.service.ReceiptNumberGenerator;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Generates simulated receipt identifiers in the approved compact format. */
@Component
public class RandomReceiptNumberGenerator implements ReceiptNumberGenerator {
    private static final String PREFIX = "CHG-";
    private static final int RANDOM_HEX_LENGTH = 16;

    /** Generates a receipt number that fits the charge table's 20-character column.
     *
     * @return receipt identifier in the form CHG- followed by 16 hexadecimal characters
     */
    @Override
    public String generate() {
        String randomHex = UUID.randomUUID().toString().replace("-", "")
                .substring(0, RANDOM_HEX_LENGTH).toUpperCase(Locale.ROOT);
        return PREFIX + randomHex;
    }
}