package com.sevennstack.autostay.housekeeping.infrastructure.realtime;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.sevennstack.autostay.housekeeping.application.event.CleaningQueueChanged;
import com.sevennstack.autostay.identity.application.usecase.AuthenticationUseCase;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Real-time channel for the cleaning queue. Housekeepers and branch managers connect to
 * /ws/housekeeping and send {"type":"auth","token":"..."} as their first message; the token
 * is never placed in the URL. After each committed queue change the server pushes
 * {"type":"cleaning-changed","assignedHousekeeperId":n} to that branch, and clients refetch by REST.
 * The token is revalidated before every push, so logout, expiry or deactivation end the channel.
 */
@Component
public class HousekeepingSocketHandler extends TextWebSocketHandler {
    private static final int SEND_TIME_LIMIT_MS = 5_000;
    private static final int BUFFER_LIMIT = 64 * 1024;

    private record Subscriber(WebSocketSession session, String token, int branchId) {
    }

    private final Map<String, Subscriber> subscribers = new ConcurrentHashMap<>();
    private final AuthenticationUseCase authentication;
    private final JsonMapper json = JsonMapper.builder().build();

    public HousekeepingSocketHandler(AuthenticationUseCase authentication) {
        this.authentication = authentication;
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
        JsonNode body;
        try {
            body = json.readTree(message.getPayload());
        } catch (JacksonException e) {
            close(session, "invalid_request");
            return;
        }
        if (!"auth".equals(body.path("type").asText())) return;
        String token = body.path("token").asText("");
        AuthenticatedUser user = validUser(token);
        if (user == null) {
            close(session, "unauthorized");
            return;
        }
        var safe = new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_LIMIT);
        subscribers.put(session.getId(), new Subscriber(safe, token, user.branchId()));
        send(safe, Map.of("type", "ready", "userId", user.userId()));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        subscribers.remove(session.getId());
    }

    /** Pushes only after the transaction commits, so clients never refetch uncommitted data. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onQueueChanged(CleaningQueueChanged event) {
        for (Subscriber subscriber : subscribers.values()) {
            if (subscriber.branchId() != event.branchId()) continue;
            if (validUser(subscriber.token()) == null) {
                subscribers.remove(subscriber.session().getId());
                close(subscriber.session(), "unauthorized");
                continue;
            }
            var payload = new java.util.HashMap<String, Object>();
            payload.put("type", "cleaning-changed");
            payload.put("assignedHousekeeperId", event.assignedHousekeeperId());
            send(subscriber.session(), payload);
        }
    }

    /** Housekeepers and managers with a branch; anything else is rejected. */
    private AuthenticatedUser validUser(String token) {
        if (token == null || token.isBlank()) return null;
        try {
            AuthenticatedUser user = authentication.authenticate(token);
            boolean allowed = user.role() == Role.HOUSEKEEPER || user.role() == Role.MANAGER;
            return allowed && user.branchId() != null ? user : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void send(WebSocketSession session, Map<String, ?> payload) {
        try {
            session.sendMessage(new TextMessage(json.writeValueAsString(payload)));
        } catch (IOException | RuntimeException e) {
            subscribers.remove(session.getId());
        }
    }

    private void close(WebSocketSession session, String code) {
        try {
            session.sendMessage(new TextMessage("{\"type\":\"session-ended\",\"code\":\"" + code + "\"}"));
            session.close(CloseStatus.POLICY_VIOLATION);
        } catch (IOException | RuntimeException ignored) {
            // the client already left
        }
    }
}
