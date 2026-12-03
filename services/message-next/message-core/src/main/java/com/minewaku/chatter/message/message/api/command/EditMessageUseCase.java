package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;
import java.util.List;

/**
 * Edits a message: new text, fewer attachments, or both. {@code content} is null to keep the text.
 * {@code keptAttachmentIds} is null to keep every attachment, otherwise the ones to keep; an edit can drop attachments
 * but never add one. Only the author may edit.
 */
public interface EditMessageUseCase extends UseCaseHandler<EditMessageUseCase.Command, EditMessageUseCase.Result> {

    record Command(long userId, long channelId, long messageId, String content, List<String> keptAttachmentIds) {}

    /** {@code changed} is false when the edit asked for what the message already was. */
    record Result(boolean changed) {}
}
