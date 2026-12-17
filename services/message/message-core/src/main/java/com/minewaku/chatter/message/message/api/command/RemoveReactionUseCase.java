package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/**
 * Removes one user's reaction from a message. Members remove their own; the guild's owner also removes anyone's.
 * Removing a reaction that is not there is not an error.
 */
public interface RemoveReactionUseCase
        extends UseCaseHandler<RemoveReactionUseCase.Command, RemoveReactionUseCase.Result> {

    /** {@code reactorId} is whose reaction goes: the caller's own id for their own. */
    record Command(long userId, long channelId, long messageId, String emoji, long reactorId) {}

    /** {@code removed} is false when there was no such reaction. */
    record Result(boolean removed) {}
}
