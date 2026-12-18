package com.sevennstack.autostay.orders.infrastructure.realtime;

import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** Registers the kitchen WebSocket for the same origins allowed by CORS. */
@Configuration
public class KitchenWebSocketConfiguration implements WebSocketConfigurer {
    private final KitchenSocketHandler handler;
    private final String[] origins;

    public KitchenWebSocketConfiguration(KitchenSocketHandler handler,
            @Value("${app.security.allowed-origins}") String origins) {
        this.handler = handler;
        this.origins = Arrays.stream(origins.split(",")).map(String::trim).filter(o -> !o.isEmpty()).toArray(String[]::new);
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/kitchen").setAllowedOrigins(origins);
    }
}
