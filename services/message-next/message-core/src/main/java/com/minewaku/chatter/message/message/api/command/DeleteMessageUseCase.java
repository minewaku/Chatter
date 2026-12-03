package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Deletes a message and releases its attachments. Deleting a message that is already gone is not an error. */
public interface DeleteMessageUseCase
        extends UseCaseHandler<DeleteMessageUseCase.Command, DeleteMessageUseCase.Result> {

    record Command(long userId, long channelId, long messageId) {}

    /** {@code deleted} is false when there was no such message. */
    record Result(boolean deleted) {}
}
