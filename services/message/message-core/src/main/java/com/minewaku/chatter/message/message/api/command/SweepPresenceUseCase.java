package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/**
 * Forgets sessions whose lifetime ran out without a heartbeat, as when an instance stopped without closing its
 * sockets, and announces the users left without a live session as offline. Safe to run on every instance at once.
 */
public interface SweepPresenceUseCase
        extends UseCaseHandler<SweepPresenceUseCase.Command, SweepPresenceUseCase.Result> {

    record Command() {}

    record Result(int wentOffline) {}
}
