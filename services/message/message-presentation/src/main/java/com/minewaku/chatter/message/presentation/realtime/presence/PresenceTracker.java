package com.minewaku.chatter.message.presentation.realtime.presence;

import com.minewaku.chatter.message.message.api.command.ConnectPresenceUseCase;
import com.minewaku.chatter.message.message.api.command.DisconnectPresenceUseCase;
import com.minewaku.chatter.message.presentation.realtime.session.RealtimeSession;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Keeps the presence of the sessions of this instance: live from {@code READY}, renewed by each heartbeat, gone when
 * the socket closes. Never throws: presence is a hint, and a Redis failure must not close a socket. A session whose
 * renewal failed is found expired by the sweep and its user shown offline until its next heartbeat.
 */
@Component
@RequiredArgsConstructor
public class PresenceTracker {

    private static final Logger log = LoggerFactory.getLogger(PresenceTracker.class);

    private final ConnectPresenceUseCase connect;
    private final DisconnectPresenceUseCase disconnect;

    /** On {@code READY} and on each heartbeat. */
    public void alive(RealtimeSession session) {
        try {
            connect.handle(new ConnectPresenceUseCase.Command(session.userId(), session.id()));
        } catch (RuntimeException e) {
            log.warn("presence not kept sessionId={}", session.id(), e);
        }
    }

    /** When a session that was ready closed; {@code userId} is read before the session forgets it. */
    public void gone(long userId, RealtimeSession session) {
        try {
            disconnect.handle(new DisconnectPresenceUseCase.Command(userId, session.id()));
        } catch (RuntimeException e) {
            log.warn("presence not released sessionId={}", session.id(), e);
        }
    }
}
