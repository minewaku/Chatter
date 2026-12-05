package com.minewaku.chatter.message.guild.api.query;

import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.shared.handler.UseCaseHandler;
import java.util.List;

/** The guilds the caller is a member of, oldest first, each with its channels. */
public interface ListMyGuildsUseCase extends UseCaseHandler<ListMyGuildsUseCase.Query, ListMyGuildsUseCase.Result> {

    record Query(long userId) {}

    record Result(List<GuildView> guilds) {}
}
