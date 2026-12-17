package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/**
 * Adds the caller's reaction to a message. Adding one the caller already has is not an error. A message carries at
 * most 20 different emoji: a new one past that is refused, more users on an existing one are not.
 */
public interface AddReactionUseCase extends UseCaseHandler<AddReactionUseCase.Command, AddReactionUseCase.Result> {

    record Command(long userId, long channelId, long messageId, String emoji) {}

    /** {@code added} is false when the caller had already reacted with this emoji. */
    record Result(boolean added) {}
}
