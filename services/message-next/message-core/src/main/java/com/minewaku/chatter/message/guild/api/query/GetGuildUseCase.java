package com.minewaku.chatter.message.guild.api.query;

import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** One guild with its channels; members only. */
public interface GetGuildUseCase extends UseCaseHandler<GetGuildUseCase.Query, GetGuildUseCase.Result> {

    record Query(long userId, long guildId) {}

    record Result(GuildView guild) {}
}
