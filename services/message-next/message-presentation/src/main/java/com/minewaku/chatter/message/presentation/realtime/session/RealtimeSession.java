package com.minewaku.chatter.message.presentation.realtime.session;

import com.minewaku.chatter.message.presentation.realtime.socket.CloseCodes;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.SessionLimitExceededException;

/**
 * One open socket. Sends go through a bounded buffer: a client that cannot keep up is closed with {@code 4005} instead
 * of slowing the fan-out for everyone. Any thread may send; the guilds of the session change only under its monitor,
 * through {@link SessionRegistry}.
 */
public final class RealtimeSession {

    private static final Logger log = LoggerFactory.getLogger(RealtimeSession.class);

    enum State {
        CONNECTED,
        IDENTIFYING,
        READY,
        CLOSED
    }

    /** A membership change for the user that arrived while the session's guilds were being read. */
    record PendingChange(long guildId, boolean added) {}

    private final WebSocketSession socket;
    private final ConcurrentWebSocketSessionDecorator sender;
    private final Instant connectedAt;
    private volatile Instant lastHeartbeatAt;

    // guarded by this
    private State state = State.CONNECTED;
    private long userId;
    private final Set<Long> guildIds = new HashSet<>();
    private final List<PendingChange> pending = new ArrayList<>();

    public RealtimeSession(WebSocketSession socket, int sendTimeLimitMillis, int sendBufferLimitBytes, Instant now) {
        this.socket = socket;
        this.sender = new ConcurrentWebSocketSessionDecorator(socket, sendTimeLimitMillis, sendBufferLimitBytes);
        this.connectedAt = now;
        this.lastHeartbeatAt = now;
    }

    public String id() {
        return socket.getId();
    }

    public synchronized long userId() {
        return userId;
    }

    public synchronized boolean isIdentified() {
        return state == State.IDENTIFYING || state == State.READY;
    }

    public synchronized boolean isReady() {
        return state == State.READY;
    }

    synchronized boolean isClosed() {
        return state == State.CLOSED;
    }

    public Instant connectedAt() {
        return connectedAt;
    }

    public Instant lastHeartbeatAt() {
        return lastHeartbeatAt;
    }

    public void heartbeat(Instant now) {
        lastHeartbeatAt = now;
    }

    public synchronized Set<Long> guildIds() {
        return Set.copyOf(guildIds);
    }

    /** Never throws: a session that cannot take the frame is closed, a broken one is cleaned up by the container. */
    public void send(String frame) {
        try {
            sender.sendMessage(new TextMessage(frame));
        } catch (SessionLimitExceededException e) {
            close(CloseCodes.TOO_SLOW);
        } catch (IOException | IllegalStateException e) {
            log.debug("realtime send failed sessionId={}", id(), e);
        }
    }

    /**
     * Closes the socket itself, not the decorator: once a limit was exceeded the decorator would replace the code with
     * its own. Closing twice is harmless.
     */
    public void close(CloseStatus status) {
        try {
            if (socket.isOpen()) {
                socket.close(status);
            }
        } catch (IOException | IllegalStateException e) {
            log.debug("realtime close failed sessionId={}", id(), e);
        }
    }

    // the transitions below are called by SessionRegistry under this session's monitor

    boolean beginIdentify(long userId) {
        if (state != State.CONNECTED) {
            return false;
        }
        this.userId = userId;
        state = State.IDENTIFYING;
        return true;
    }

    /** False when the session closed meanwhile; the snapshot, then the queued changes, become its guilds. */
    boolean finishIdentify(Set<Long> snapshot) {
        if (state != State.IDENTIFYING) {
            return false;
        }
        guildIds.addAll(snapshot);
        for (PendingChange change : pending) {
            apply(change);
        }
        pending.clear();
        state = State.READY;
        return true;
    }

    /**
     * True when the change is applied now and changed the guilds; while identifying it is queued and false is
     * returned, since the session is told about its guilds by {@code READY}.
     */
    boolean change(PendingChange change) {
        return switch (state) {
            case IDENTIFYING -> {
                pending.add(change);
                yield false;
            }
            case READY -> apply(change);
            case CONNECTED, CLOSED -> false;
        };
    }

    Set<Long> markClosed() {
        state = State.CLOSED;
        pending.clear();
        Set<Long> former = Set.copyOf(guildIds);
        guildIds.clear();
        return former;
    }

    private boolean apply(PendingChange change) {
        return change.added() ? guildIds.add(change.guildId()) : guildIds.remove(change.guildId());
    }

    @Override
    public String toString() {
        return "RealtimeSession[" + id() + "]";
    }
}
