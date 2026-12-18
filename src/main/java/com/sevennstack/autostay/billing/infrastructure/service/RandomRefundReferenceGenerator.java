package com.sevennstack.autostay.billing.infrastructure.service;

import com.sevennstack.autostay.billing.domain.service.RefundReferenceGenerator;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Generates simulated refund references in a distinct format from payment receipts. */
@Component
public class RandomRefundReferenceGenerator implements RefundReferenceGenerator {
    private static final String PREFIX = "RFD-";
    private static final int RANDOM_HEX_LENGTH = 16;

    /** Generates a random reference that fits the refund table's reference column.
     *
     * @return reference in the form RFD- followed by 16 hexadecimal characters
     */
    @Override
    public String generate() {
        String randomHex = UUID.randomUUID().toString().replace("-", "")
                .substring(0, RANDOM_HEX_LENGTH).toUpperCase(Locale.ROOT);
        return PREFIX + randomHex;
    }
}