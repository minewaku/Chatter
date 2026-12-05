package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Changes a guild's name or description; owner only. A null field is left as it is; an empty description clears it. */
public interface UpdateGuildUseCase extends UseCaseHandler<UpdateGuildUseCase.Command, UpdateGuildUseCase.Result> {

    record Command(long userId, long guildId, String name, String description) {}

    record Result(GuildView guild) {}
}
