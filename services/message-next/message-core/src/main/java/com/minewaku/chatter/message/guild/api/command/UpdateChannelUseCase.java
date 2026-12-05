package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.guild.api.view.ChannelView;
import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Changes a channel's name or topic; owner of its guild only. A null field is left as it is; an empty topic clears it. */
public interface UpdateChannelUseCase extends UseCaseHandler<UpdateChannelUseCase.Command, UpdateChannelUseCase.Result> {

    record Command(long userId, long channelId, String name, String topic) {}

    record Result(ChannelView channel) {}
}
