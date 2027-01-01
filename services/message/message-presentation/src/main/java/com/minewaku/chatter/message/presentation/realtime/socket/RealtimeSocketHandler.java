package com.minewaku.chatter.message.presentation.realtime.socket;

import com.minewaku.chatter.message.guild.api.query.ListMyGuildsUseCase;
import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.presentation.realtime.RealtimeProperties;
import com.minewaku.chatter.message.presentation.realtime.presence.PresenceTracker;
import com.minewaku.chatter.message.presentation.realtime.session.RealtimeSession;
import com.minewaku.chatter.message.presentation.realtime.session.SessionRegistry;
import com.minewaku.chatter.message.presentation.realtime.socket.FrameCodec.ClientFrame;
import com.minewaku.chatter.message.presentation.shared.security.AccessPrincipal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * The realtime protocol (research R16): {@code HELLO} on connect, then {@code IDENTIFY} with the access token, answered
 * by {@code READY}; then {@code HEARTBEAT}, answered by {@code HEARTBEAT_ACK}. The token is only checked here: the
 * socket stays open after it expires, and from then on membership events decide what the session receives.
 *
 * <p>A ready session keeps its user's presence alive through {@link PresenceTracker}: from {@code READY}, at each
 * heartbeat, until it closes.
 *
 * <p>The container calls the handler one frame at a time per socket, so a session's frames never race each other.
 */
@Component
public class RealtimeSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(RealtimeSocketHandler.class);

    private final SessionRegistry registry;
    private final FrameCodec codec;
    private final JwtDecoder tokens;
    private final ListMyGuildsUseCase myGuilds;
    private final PresenceTracker presence;
    private final RealtimeProperties properties;
    private final Clock clock;
    private final ConcurrentHashMap<String, RealtimeSession> sessions = new ConcurrentHashMap<>();

    public RealtimeSocketHandler(
            SessionRegistry registry,
            FrameCodec codec,
            JwtDecoder tokens,
            ListMyGuildsUseCase myGuilds,
            PresenceTracker presence,
            RealtimeProperties properties,
            Clock clock) {
        this.registry = registry;
        this.codec = codec;
        this.tokens = tokens;
        this.myGuilds = myGuilds;
        this.presence = presence;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession socket) {
        socket.setTextMessageSizeLimit(Math.toIntExact(properties.maxFrameSize().toBytes()));
        RealtimeSession session = new RealtimeSession(
                socket,
                Math.toIntExact(properties.sendTimeLimit().toMillis()),
                Math.toIntExact(properties.sendBufferLimit().toBytes()),
                clock.instant());
        sessions.put(socket.getId(), session);
        registry.opened(session);
        session.send(codec.hello(properties.heartbeatInterval().toMillis()));
    }

    @Override
    protected void handleTextMessage(WebSocketSession socket, TextMessage message) {
        RealtimeSession session = sessions.get(socket.getId());
        if (session == null) {
            return;
        }
        Optional<ClientFrame> frame = codec.read(message.getPayload());
        if (frame.isEmpty()) {
            session.close(CloseCodes.MALFORMED_FRAME);
            return;
        }
        switch (frame.get().op()) {
            case IDENTIFY -> identify(session, frame.get().token());
            case HEARTBEAT -> {
                if (!session.isReady()) {
                    session.close(CloseCodes.NOT_IDENTIFIED);
                    return;
                }
                session.heartbeat(clock.instant());
                session.send(codec.heartbeatAck());
                presence.alive(session);
            }
        }
    }

    private void identify(RealtimeSession session, String token) {
        if (session.isIdentified()) {
            session.close(CloseCodes.MALFORMED_FRAME); // IDENTIFY is sent once
            return;
        }
        long userId;
        try {
            userId = AccessPrincipal.from(tokens.decode(token)).userId();
        } catch (JwtException | OAuth2AuthenticationException e) {
            session.close(CloseCodes.INVALID_TOKEN);
            return;
        }
        Set<Long> guildIds;
        try {
            guildIds = registry.identify(session, userId, () -> guildsOf(userId));
        } catch (RuntimeException e) {
            log.warn("realtime identify failed userId={}", userId, e);
            session.close(CloseStatus.SERVER_ERROR);
            return;
        }
        if (guildIds == null) {
            return; // closed meanwhile
        }
        session.heartbeat(clock.instant()); // the heartbeat clock starts at READY
        session.send(codec.ready(userId, guildIds.stream().sorted().toList()));
        presence.alive(session);
    }

    private List<Long> guildsOf(long userId) {
        return myGuilds.handle(new ListMyGuildsUseCase.Query(userId)).guilds().stream()
                .map(GuildView::id)
                .toList();
    }

    @Override
    public void handleTransportError(WebSocketSession socket, Throwable exception) {
        log.debug("realtime transport error sessionId={}", socket.getId(), exception);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession socket, CloseStatus status) {
        RealtimeSession session = sessions.remove(socket.getId());
        if (session != null) {
            boolean wasReady = session.isReady();
            long userId = session.userId();
            registry.closed(session);
            if (wasReady) {
                presence.gone(userId, session);
            }
        }
    }
}
