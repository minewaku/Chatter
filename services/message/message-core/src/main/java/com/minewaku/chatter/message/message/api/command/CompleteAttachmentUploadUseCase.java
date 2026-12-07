package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/**
 * Step 3 of an attachment upload, called right after the file was sent to storage: checks the file arrived, learns its
 * real size, and for images its format and dimensions. Repeating it is safe.
 */
public interface CompleteAttachmentUploadUseCase
        extends UseCaseHandler<CompleteAttachmentUploadUseCase.Command, CompleteAttachmentUploadUseCase.Result> {

    record Command(long userId, String attachmentId) {}

    /** {@code width} and {@code height} are null for anything that is not an image. */
    record Result(
            String attachmentId,
            String fileName,
            String contentType,
            long size,
            Integer width,
            Integer height,
            boolean alreadyCompleted) {}
}
