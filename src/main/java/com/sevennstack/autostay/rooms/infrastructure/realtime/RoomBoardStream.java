package com.sevennstack.autostay.rooms.infrastructure.realtime;

import com.sevennstack.autostay.identity.application.usecase.AuthenticationUseCase;
import com.sevennstack.autostay.identity.domain.exception.AuthenticationFailedException;
import com.sevennstack.autostay.rooms.application.model.BoardRevision;
import com.sevennstack.autostay.rooms.application.usecase.RoomBoardUseCase;
import com.sevennstack.autostay.rooms.infrastructure.config.BoardStreamProperties;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.BoardStreamError;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.BoardStreamEvent;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
public class RoomBoardStream {
    private static final Logger LOGGER = LoggerFactory.getLogger(RoomBoardStream.class);
    private final RoomBoardUseCase roomBoardUseCase;
    private final AuthenticationUseCase authenticationUseCase;
    private final BoardStreamProperties properties;
    private final Clock clock;
    private final Map<Long, Subscription> subscriptions = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();
    // At most one delivery per active subscription; a slow connection cannot queue unbounded work.
    private final ExecutorService delivery = Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("room-board-", 0).factory());

    public RoomBoardStream(RoomBoardUseCase roomBoardUseCase, AuthenticationUseCase authenticationUseCase,
            BoardStreamProperties properties, Clock clock) {
        this.roomBoardUseCase = roomBoardUseCase;
        this.authenticationUseCase = authenticationUseCase;
        this.properties = properties;
        this.clock = clock;
    }

    public synchronized SseEmitter open(AuthenticatedUser actor, String token, Integer requestedBranch) {
        int branchId = roomBoardUseCase.authorizeStream(actor, requestedBranch);
        if (subscriptions.size() >= properties.maxConnections()) throw new ConflictException("board_connection_limit");
        var revision = roomBoardUseCase.revision(actor, branchId);
        var subscription = new Subscription(sequence.incrementAndGet(), actor, token, branchId,
                new SseEmitter(properties.streamTimeout().toMillis()));
        subscription.emitter.onCompletion(() -> subscriptions.remove(subscription.id));
        subscription.emitter.onTimeout(() -> subscription.close());
        subscription.emitter.onError(error -> subscriptions.remove(subscription.id));
        // Ready always requests a fresh REST snapshot, including after reconnection; no replay log is required.
        if (subscription.send("board-ready", revision)) subscriptions.put(subscription.id, subscription);
        return subscription.emitter;
    }

    public void refresh() {
        var branches = subscriptions.values().stream().collect(Collectors.groupingBy(subscription -> subscription.branchId));
        branches.forEach((branchId, listeners) -> {
            try {
                // A separate read-only transaction sees committed changes only, including writes by other modules.
                var revision = roomBoardUseCase.revision(listeners.getFirst().actor, branchId);
                listeners.forEach(subscription -> subscription.deliver(revision, false));
            } catch (RuntimeException exception) {
                LOGGER.warn("Room board refresh unavailable for branch {}", branchId, exception);
                listeners.forEach(subscription -> subscription.deliver(null, true));
            }
        });
    }

    @PreDestroy
    public void shutdown() {
        subscriptions.values().forEach(Subscription::close);
        delivery.shutdownNow();
    }

    private final class Subscription {
        private final long id;
        private final AuthenticatedUser actor;
        // Retained only for revalidation during this connection; never logged or serialized.
        private final String token;
        private final int branchId;
        private final SseEmitter emitter;
        private final AtomicBoolean busy = new AtomicBoolean();
        private String lastRevision;
        private Instant lastSent;

        private Subscription(long id, AuthenticatedUser actor, String token, int branchId, SseEmitter emitter) {
            this.id = id;
            this.actor = actor;
            this.token = token;
            this.branchId = branchId;
            this.emitter = emitter;
        }

        private void deliver(BoardRevision revision, boolean unavailable) {
            if (!busy.compareAndSet(false, true)) return;
            delivery.execute(() -> {
                try {
                    if (!subscriptions.containsKey(id)) return;
                    var current = authenticationUseCase.authenticate(token);
                    roomBoardUseCase.authorizeStream(current, branchId);
                    if (unavailable) end("board-error", "stream_unavailable");
                    else if (!revision.revision().equals(lastRevision)) send("board-changed", revision);
                    else if (!clock.instant().isBefore(lastSent.plus(properties.heartbeatInterval()))) send("heartbeat", revision);
                } catch (AuthenticationFailedException exception) {
                    end("session-ended", "unauthorized");
                } catch (ForbiddenException exception) {
                    end("session-ended", "forbidden");
                } catch (RuntimeException exception) {
                    end("board-error", "stream_unavailable");
                } finally {
                    busy.set(false);
                }
            });
        }

        private boolean send(String event, BoardRevision revision) {
            try {
                emitter.send(SseEmitter.event().name(event).id(revision.revision())
                        .reconnectTime(properties.pollInterval().toMillis()).data(BoardStreamEvent.from(revision)));
                lastRevision = revision.revision();
                lastSent = clock.instant();
                return true;
            } catch (IOException | IllegalStateException exception) {
                close();
                return false;
            }
        }

        private void end(String event, String code) {
            try {
                emitter.send(SseEmitter.event().name(event).data(new BoardStreamError(code, clock.instant())));
            } catch (IOException | IllegalStateException ignored) {
                // The client may already have disconnected.
            } finally {
                close();
            }
        }

        private void close() {
            subscriptions.remove(id);
            emitter.complete();
        }
    }
}
