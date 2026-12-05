package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Lifts a ban; owner only. Not an error when there was none. The user must join again by invite. */
public interface UnbanMemberUseCase extends UseCaseHandler<UnbanMemberUseCase.Command, UnbanMemberUseCase.Result> {

    record Command(long userId, long guildId, long targetId) {}

    record Result(boolean unbanned) {}
}
