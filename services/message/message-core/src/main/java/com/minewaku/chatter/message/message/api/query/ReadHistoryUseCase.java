package com.minewaku.chatter.message.message.api.query;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;
import java.time.Instant;
import java.util.List;

/**
 * One page of a channel's messages, for members of its guild. The page is anchored on at most one of {@code before},
 * {@code after} or {@code around}, all message ids; without an anchor it holds the newest messages. {@code after} is
 * how a client fills what it missed while disconnected: it pages forward with the newest id it received until a page
 * comes back short.
 */
public interface ReadHistoryUseCase extends UseCaseHandler<ReadHistoryUseCase.Query, ReadHistoryUseCase.Result> {

    int DEFAULT_LIMIT = 50;
    int MAX_LIMIT = 100;

    /** {@code limit} null means {@link #DEFAULT_LIMIT}. */
    record Query(long userId, long channelId, Long before, Long after, Long around, Integer limit) {}

    /** Newest first, whatever the anchor. Shorter than the limit when the channel has no more in that direction. */
    record Result(List<MessageView> messages) {}

    /**
     * {@code replyTo} and {@code editedAt} are null when absent; {@code createdAt} is read from the id.
     * {@code reactions} are as the reader sees them, in the order of each emoji's first reaction; empty when none.
     */
    record MessageView(
            long id,
            long channelId,
            long authorId,
            String content,
            Long replyTo,
            List<AttachmentView> attachments,
            Instant createdAt,
            Instant editedAt,
            List<ReactionView> reactions) {}

    /** {@code me} is true when the reader is one of the {@code count} users who reacted with {@code emoji}. */
    record ReactionView(String emoji, int count, boolean me) {}

    /** {@code width} and {@code height} are null for anything that is not an image. */
    record AttachmentView(
            String id, String fileName, String contentType, long size, Integer width, Integer height) {}
}
