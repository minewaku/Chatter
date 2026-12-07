package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Step 1 of an attachment upload: one ticket per file the client is about to send straight to storage. */
public interface RequestAttachmentUploadsUseCase
        extends UseCaseHandler<RequestAttachmentUploadsUseCase.Command, RequestAttachmentUploadsUseCase.Result> {

    record Command(long userId, long channelId, List<FileToUpload> files) {}

    /** What the client declares about one file; nothing here is known to be true yet. */
    record FileToUpload(String fileName, String contentType, long sizeBytes) {}

    /** The tickets, in the order of the files. */
    record Result(List<Ticket> tickets) {}

    /**
     * {@code attachmentId} is what the client completes and later names in the message. Send {@code method} to
     * {@code uploadUrl} with {@code headers}; for form uploads add {@code fields} and the file as multipart form data.
     */
    record Ticket(
            String attachmentId,
            String uploadUrl,
            String method,
            Map<String, String> headers,
            Map<String, String> fields,
            Instant expiresAt) {}
}
