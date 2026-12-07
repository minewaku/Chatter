package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Bans a user, member or not, and removes the membership; owner only, never the owner. {@code reason} is optional, at most 512 characters. */
public interface BanMemberUseCase extends UseCaseHandler<BanMemberUseCase.Command, BanMemberUseCase.Result> {

    record Command(long userId, long guildId, long targetId, String reason) {}

    record Result(boolean removed) {}
}
