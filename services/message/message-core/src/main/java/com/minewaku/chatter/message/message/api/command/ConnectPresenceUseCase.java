package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/**
 * Marks one realtime session of the user as alive until the session lifetime runs out; called when the session is
 * ready and again on each heartbeat. When the user had no live session before, the guilds they belong to are told they
 * are online.
 */
public interface ConnectPresenceUseCase
        extends UseCaseHandler<ConnectPresenceUseCase.Command, ConnectPresenceUseCase.Result> {

    /** {@code sessionKey} names the session uniquely across instances. */
    record Command(long userId, String sessionKey) {}

    record Result(boolean cameOnline) {}
}
