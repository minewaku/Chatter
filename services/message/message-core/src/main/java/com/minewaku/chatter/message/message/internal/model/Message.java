package com.minewaku.chatter.message.message.internal.model;

import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * One message in one channel. It never changes: an edit makes a new record. The time it was sent is carried by
 * {@code id}, not stored again. {@code replyTo} is null unless the message answers another one; it is only a pointer,
 * so the message it names may since have been deleted. {@code editedAt} is null until the text is edited.
 */
public record Message(
        MessageId id,
        ChannelId channelId,
        UserId authorId,
        MessageContent content,
        MessageId replyTo,
        List<Attachment> attachments,
        Instant editedAt) {

    public static final int MAX_ATTACHMENTS = 10;

    public Message {
        Objects.requireNonNull(id, "message id must not be null");
        Objects.requireNonNull(channelId, "channel id must not be null");
        Objects.requireNonNull(authorId, "author id must not be null");
        Objects.requireNonNull(content, "content must not be null");
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
        if (attachments.size() > MAX_ATTACHMENTS) {
            throw new InvalidValueException(
                    "attachments", "too_many_attachments", "A message holds at most 10 attachments.");
        }
        if (new HashSet<>(attachments.stream().map(Attachment::id).toList()).size() != attachments.size()) {
            throw new InvalidValueException(
                    "attachments", "duplicate_attachment", "An attachment can be sent once per message.");
        }
        if (content.isEmpty() && attachments.isEmpty()) {
            throw new InvalidValueException(
                    MessageContent.FIELD, "message_empty", "A message needs text or at least one attachment.");
        }
        if (id.equals(replyTo)) {
            throw new IllegalArgumentException("a message cannot reply to itself");
        }
    }

    public boolean isAuthoredBy(UserId userId) {
        return authorId.equals(userId);
    }

    public boolean isReply() {
        return replyTo != null;
    }

    /** True when one of the attachments has this id. */
    public boolean holds(AttachmentId attachmentId) {
        return attachments.stream().anyMatch(attachment -> attachment.id().equals(attachmentId));
    }

    public boolean isEdited() {
        return editedAt != null;
    }

    /** The same message with new text, marked as edited at {@code now}. */
    public Message withContent(MessageContent newContent, Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        return new Message(id, channelId, authorId, newContent, replyTo, attachments, now);
    }
}
