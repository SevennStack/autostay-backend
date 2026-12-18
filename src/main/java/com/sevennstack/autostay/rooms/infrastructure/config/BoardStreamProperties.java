package com.sevennstack.autostay.rooms.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("app.board")
public record BoardStreamProperties(@DefaultValue("2s") Duration pollInterval,
        @DefaultValue("15s") Duration heartbeatInterval, @DefaultValue("5m") Duration streamTimeout,
        @DefaultValue("100") int maxConnections) {
    public BoardStreamProperties {
        if (pollInterval == null || pollInterval.toMillis() < 1 || heartbeatInterval == null
                || heartbeatInterval.toMillis() < 1 || streamTimeout == null || streamTimeout.toMillis() < 1
                || maxConnections < 1) {
            throw new IllegalArgumentException("Room board intervals, timeout and connection limit must be positive");
        }
    }
}
