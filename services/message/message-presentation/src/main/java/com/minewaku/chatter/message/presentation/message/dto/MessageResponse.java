package com.minewaku.chatter.message.presentation.message.dto;

import com.minewaku.chatter.message.message.api.query.ReadHistoryUseCase;
import java.time.Instant;
import java.util.List;

/**
 * One message as history returns it. Ids are strings, since a 64-bit id does not fit in a JavaScript number. An
 * attachment is served at {@code {public storage URL}/messages/{channelId}/{attachment id}}, which the client builds.
 */
public record MessageResponse(
        String id,
        String channelId,
        String authorId,
        String content,
        String replyTo,
        List<AttachmentResponse> attachments,
        Instant createdAt,
        Instant editedAt,
        List<ReactionResponse> reactions) {

    public record AttachmentResponse(
            String id, String fileName, String contentType, long size, Integer width, Integer height) {}

    /** {@code me} is true when the reader is one of the {@code count} users who reacted with {@code emoji}. */
    public record ReactionResponse(String emoji, int count, boolean me) {}

    public static MessageResponse from(ReadHistoryUseCase.MessageView view) {
        return new MessageResponse(
                Long.toString(view.id()),
                Long.toString(view.channelId()),
                Long.toString(view.authorId()),
                view.content(),
                view.replyTo() == null ? null : Long.toString(view.replyTo()),
                view.attachments().stream()
                        .map(attachment -> new AttachmentResponse(
                                attachment.id(),
                                attachment.fileName(),
                                attachment.contentType(),
                                attachment.size(),
                                attachment.width(),
                                attachment.height()))
                        .toList(),
                view.createdAt(),
                view.editedAt(),
                view.reactions().stream()
                        .map(reaction -> new ReactionResponse(reaction.emoji(), reaction.count(), reaction.me()))
                        .toList());
    }
}
