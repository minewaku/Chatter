package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Forgets one realtime session of the user; when it was their last live one, their guilds are told they are offline. */
public interface DisconnectPresenceUseCase
        extends UseCaseHandler<DisconnectPresenceUseCase.Command, DisconnectPresenceUseCase.Result> {

    record Command(long userId, String sessionKey) {}

    record Result(boolean wentOffline) {}
}
