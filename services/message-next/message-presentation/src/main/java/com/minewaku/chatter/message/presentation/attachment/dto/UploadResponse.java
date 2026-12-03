package com.minewaku.chatter.message.presentation.attachment.dto;

import com.minewaku.chatter.message.message.api.command.RequestAttachmentUploadsUseCase;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * One ticket per file, in the order of the request. Send {@code method} to {@code uploadUrl} with exactly
 * {@code headers}, then complete the upload with {@code attachmentId}.
 */
public record UploadResponse(List<Ticket> tickets) {

    public record Ticket(
            String attachmentId,
            String uploadUrl,
            String method,
            Map<String, String> headers,
            Map<String, String> fields,
            Instant expiresAt) {}

    public static UploadResponse from(RequestAttachmentUploadsUseCase.Result result) {
        return new UploadResponse(result.tickets().stream()
                .map(ticket -> new Ticket(
                        ticket.attachmentId(),
                        ticket.uploadUrl(),
                        ticket.method(),
                        ticket.headers(),
                        ticket.fields(),
                        ticket.expiresAt()))
                .toList());
    }
}
