package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Removes the guild's icon; owner only. Not an error when there is none. */
public interface RemoveGuildIconUseCase
        extends UseCaseHandler<RemoveGuildIconUseCase.Command, RemoveGuildIconUseCase.Result> {

    record Command(long userId, long guildId) {}

    record Result(boolean removed) {}
}
