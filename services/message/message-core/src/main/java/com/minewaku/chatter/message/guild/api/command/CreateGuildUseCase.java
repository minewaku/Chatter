package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Creates a guild owned by the caller, with the caller as its only member and a first channel named {@code general}. */
public interface CreateGuildUseCase extends UseCaseHandler<CreateGuildUseCase.Command, CreateGuildUseCase.Result> {

    record Command(long userId, String name, String description) {}

    record Result(GuildView guild) {}
}
