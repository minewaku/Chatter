package com.minewaku.chatter.message.message.internal.application.query;

import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException.Reason;
import com.minewaku.chatter.message.message.api.query.ReadHistoryUseCase;
import com.minewaku.chatter.message.message.internal.model.Attachment;
import com.minewaku.chatter.message.message.internal.model.Message;
import com.minewaku.chatter.message.message.internal.model.MessageId;
import com.minewaku.chatter.message.message.internal.model.ReactionSummary;
import com.minewaku.chatter.message.message.internal.port.ChannelMembership;
import com.minewaku.chatter.message.message.internal.port.MessageIdGenerator;
import com.minewaku.chatter.message.message.internal.port.repository.MessageRepository;
import com.minewaku.chatter.message.message.internal.port.repository.ReactionRepository;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/**
 * Reads a page of history (spec 015 research R15). {@code around} is put together from the other two reads: the
 * messages right after the anchor, the anchor itself if it still exists, then older ones to fill the page. A deleted
 * anchor is not an error; the page is simply centred on where it was.
 */
@Service
public class ReadHistoryService implements ReadHistoryUseCase {

    private final MessageRepository messages;
    private final ChannelMembership membership;
    private final MessageIdGenerator messageIds;
    private final ReactionRepository reactions;

    public ReadHistoryService(
            MessageRepository messages,
            ChannelMembership membership,
            MessageIdGenerator messageIds,
            ReactionRepository reactions) {
        this.messages = messages;
        this.membership = membership;
        this.messageIds = messageIds;
        this.reactions = reactions;
    }

    @Override
    public Result handle(Query query) {
        int limit = limitOf(query.limit());
        long anchors = Stream.of(query.before(), query.after(), query.around())
                .filter(Objects::nonNull)
                .count();
        if (anchors > 1) {
            throw new InvalidValueException(
                    "anchor", "history_anchor", "Give at most one of before, after and around.");
        }
        UserId readerId = UserId.of(query.userId());
        ChannelId channelId = ChannelId.of(query.channelId());
        if (!membership.canPost(readerId, channelId)) {
            throw new MessageAccessDeniedException(Reason.NOT_A_MEMBER);
        }

        List<Message> page;
        if (query.after() != null) {
            page = messages.readAfter(channelId, MessageId.of(query.after()), limit);
        } else if (query.around() != null) {
            page = around(channelId, MessageId.of(query.around()), limit);
        } else {
            MessageId before = query.before() == null ? null : MessageId.of(query.before());
            page = messages.readBefore(channelId, before, limit);
        }
        if (page.isEmpty()) {
            return new Result(List.of());
        }
        Map<MessageId, List<ReactionSummary>> summaries =
                reactions.summaries(channelId, page.stream().map(Message::id).toList(), readerId);
        return new Result(page.stream()
                .map(message -> toView(message, summaries.getOrDefault(message.id(), List.of())))
                .toList());
    }

    private List<Message> around(ChannelId channelId, MessageId anchor, int limit) {
        List<Message> page = new ArrayList<>(messages.readAfter(channelId, anchor, (limit - 1) / 2));
        if (page.size() < limit) {
            messages.find(channelId, anchor).ifPresent(page::add);
        }
        int older = limit - page.size();
        if (older > 0) {
            page.addAll(messages.readBefore(channelId, anchor, older));
        }
        return page;
    }

    private static int limitOf(Integer requested) {
        if (requested == null) {
            return DEFAULT_LIMIT;
        }
        if (requested < 1 || requested > MAX_LIMIT) {
            throw new InvalidValueException("limit", "history_limit", "The limit must be 1 to 100.");
        }
        return requested;
    }

    private MessageView toView(Message message, List<ReactionSummary> summaries) {
        return new MessageView(
                message.id().value(),
                message.channelId().value(),
                message.authorId().value(),
                message.content().value(),
                message.replyTo() == null ? null : message.replyTo().value(),
                message.attachments().stream().map(ReadHistoryService::toView).toList(),
                messageIds.timeOf(message.id()),
                message.editedAt(),
                summaries.stream()
                        .map(summary -> new ReactionView(summary.emoji().value(), summary.count(), summary.me()))
                        .toList());
    }

    private static AttachmentView toView(Attachment attachment) {
        return new AttachmentView(
                attachment.id().value().toString(),
                attachment.fileName(),
                attachment.contentType(),
                attachment.size(),
                attachment.width(),
                attachment.height());
    }
}
