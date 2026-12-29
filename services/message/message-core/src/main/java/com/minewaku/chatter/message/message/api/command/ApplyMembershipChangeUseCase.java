package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/**
 * Tells the message context that the guild context announced a change of who may do what (research R16, R17), so
 * access it remembers is dropped.
 */
public interface ApplyMembershipChangeUseCase
        extends UseCaseHandler<ApplyMembershipChangeUseCase.Command, ApplyMembershipChangeUseCase.Result> {

    sealed interface Command {}

    /** The user left, was removed, or gained or lost ownership of the guild. */
    record MemberChanged(long guildId, long userId) implements Command {}

    record ChannelDeleted(long channelId) implements Command {}

    record GuildDeleted(long guildId) implements Command {}

    /** A change that does not say whose access it takes away. */
    record UnknownChange() implements Command {}

    record Result() {}
}
