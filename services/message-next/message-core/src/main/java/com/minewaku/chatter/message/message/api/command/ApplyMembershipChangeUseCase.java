package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/**
 * Tells the message context that the guild context announced a change of who may do what (research R16, R17), so
 * access it remembers is dropped. Also told when the stream of those announcements stops and starts again: while it is
 * stopped nothing may be remembered, since a change could go unannounced.
 */
public interface ApplyMembershipChangeUseCase
        extends UseCaseHandler<ApplyMembershipChangeUseCase.Command, ApplyMembershipChangeUseCase.Result> {

    sealed interface Command {}

    /** The user left, was removed, or gained or lost ownership of the guild. */
    record MemberChanged(long guildId, long userId) implements Command {}

    record ChannelDeleted(long channelId) implements Command {}

    record GuildDeleted(long guildId) implements Command {}

    /** Changes may be missed from now on. */
    record FeedStopped() implements Command {}

    /** Every change from now on will be announced. */
    record FeedStarted() implements Command {}

    record Result() {}
}
