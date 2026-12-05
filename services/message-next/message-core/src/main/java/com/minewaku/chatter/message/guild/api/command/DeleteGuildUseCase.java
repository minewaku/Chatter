package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Deletes a guild and everything in it; owner only. Every channel is queued for purge in the same transaction. */
public interface DeleteGuildUseCase extends UseCaseHandler<DeleteGuildUseCase.Command, DeleteGuildUseCase.Result> {

    record Command(long userId, long guildId) {}

    record Result() {}
}
