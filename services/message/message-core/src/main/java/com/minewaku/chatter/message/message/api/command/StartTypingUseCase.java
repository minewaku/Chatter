package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/**
 * Tells the members of a channel's guild that the caller is typing there. Members only. Repeats within the typing
 * interval are accepted and not announced again.
 */
public interface StartTypingUseCase extends UseCaseHandler<StartTypingUseCase.Command, StartTypingUseCase.Result> {

    record Command(long userId, long channelId) {}

    /** {@code announced} is false for a repeat inside the typing interval. */
    record Result(boolean announced) {}
}
