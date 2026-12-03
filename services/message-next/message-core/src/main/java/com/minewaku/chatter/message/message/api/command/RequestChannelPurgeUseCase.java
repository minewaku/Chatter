package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;
import java.time.Instant;

/**
 * Schedules the removal of the files and messages of a channel that was deleted. Call it inside the transaction that
 * deletes the channel, so the two are committed together.
 */
public interface RequestChannelPurgeUseCase
        extends UseCaseHandler<RequestChannelPurgeUseCase.Command, RequestChannelPurgeUseCase.Result> {

    record Command(long channelId, Instant channelCreatedAt) {}

    record Result() {}
}
