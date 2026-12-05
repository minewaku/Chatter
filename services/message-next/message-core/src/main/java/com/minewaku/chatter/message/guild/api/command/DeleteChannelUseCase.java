package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Deletes a channel; owner of its guild only. Its messages and files are queued for purge in the same transaction. */
public interface DeleteChannelUseCase extends UseCaseHandler<DeleteChannelUseCase.Command, DeleteChannelUseCase.Result> {

    record Command(long userId, long channelId) {}

    record Result() {}
}
