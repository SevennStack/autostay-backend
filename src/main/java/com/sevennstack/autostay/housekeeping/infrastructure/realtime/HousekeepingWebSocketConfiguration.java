package com.sevennstack.autostay.housekeeping.infrastructure.realtime;

import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** Registers the housekeeping WebSocket for the same origins allowed by CORS. */
@Configuration
@EnableWebSocket
public class HousekeepingWebSocketConfiguration implements WebSocketConfigurer {
    private final HousekeepingSocketHandler handler;
    private final String[] origins;

    public HousekeepingWebSocketConfiguration(HousekeepingSocketHandler handler,
            @Value("${app.security.allowed-origins}") String origins) {
        this.handler = handler;
        this.origins = Arrays.stream(origins.split(",")).map(String::trim).filter(o -> !o.isEmpty()).toArray(String[]::new);
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/housekeeping").setAllowedOrigins(origins);
    }
}
