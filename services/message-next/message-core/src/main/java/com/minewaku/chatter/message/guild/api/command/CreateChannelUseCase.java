package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.guild.api.view.ChannelView;
import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Adds a channel to a guild; owner only. */
public interface CreateChannelUseCase extends UseCaseHandler<CreateChannelUseCase.Command, CreateChannelUseCase.Result> {

    record Command(long userId, long guildId, String name, String topic) {}

    record Result(ChannelView channel) {}
}
