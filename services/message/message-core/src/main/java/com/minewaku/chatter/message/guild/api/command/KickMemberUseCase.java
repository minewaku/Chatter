package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Removes a member; owner only, never the owner. Kicking someone who is not a member changes nothing ({@code removed} false). The user may join again with any invite. */
public interface KickMemberUseCase extends UseCaseHandler<KickMemberUseCase.Command, KickMemberUseCase.Result> {

    record Command(long userId, long guildId, long targetId) {}

    record Result(boolean removed) {}
}
