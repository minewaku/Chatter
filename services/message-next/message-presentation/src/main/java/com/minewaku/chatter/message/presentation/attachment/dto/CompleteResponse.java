package com.minewaku.chatter.message.presentation.attachment.dto;

import com.minewaku.chatter.message.message.api.command.CompleteAttachmentUploadUseCase;

/** What the stored file really is. {@code width} and {@code height} are null for anything that is not an image. */
public record CompleteResponse(
        String attachmentId, String fileName, String contentType, long size, Integer width, Integer height) {

    public static CompleteResponse from(CompleteAttachmentUploadUseCase.Result result) {
        return new CompleteResponse(
                result.attachmentId(),
                result.fileName(),
                result.contentType(),
                result.size(),
                result.width(),
                result.height());
    }
}
