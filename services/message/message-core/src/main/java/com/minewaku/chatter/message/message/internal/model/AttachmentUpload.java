package com.minewaku.chatter.message.message.internal.model;

import com.minewaku.chatter.message.shared.model.ChannelId;
import com.minewaku.chatter.message.shared.model.UserId;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * One row of the upload ledger: a stored file that no message references, or that is about to be referenced or
 * released. Every file that can exist in storage has a row until it is either deleted or known to belong to a message,
 * and every upload ticket has one until it can no longer deliver a file.
 *
 * <ul>
 *   <li>{@code attachment} holds what the client declared while {@code PENDING}, and what the file really is once
 *       {@code UPLOADED}.
 *   <li>{@code expiresAt} is set only while the upload can still move forward: the end of the ticket for
 *       {@code PENDING}, the last moment it can be sent for {@code UPLOADED}.
 *   <li>{@code messageId} is set only for {@code CLAIMED} and {@code RELEASING}: the message the file is going into, or
 *       coming out of.
 *   <li>{@code deleteAfter} is when the sweeper looks at the row. Never earlier than {@code ticketClosedAt}.
 *   <li>{@code ticketClosedAt} is when nothing can arrive through the ticket any more: its end plus the grace for an
 *       upload that started just before it. A signed address cannot be revoked, so neither the file nor the row may go
 *       before this; it never changes. Null only for a releasing row written after the first row was long gone, when
 *       the ticket is known to be closed.
 * </ul>
 */
public record AttachmentUpload(
        ChannelId channelId,
        UserId ownerId,
        UploadState state,
        Attachment attachment,
        MessageId messageId,
        Instant expiresAt,
        Instant deleteAfter,
        Instant ticketClosedAt,
        Instant createdAt) {

    public AttachmentUpload {
        Objects.requireNonNull(channelId, "channel id must not be null");
        Objects.requireNonNull(ownerId, "owner id must not be null");
        Objects.requireNonNull(state, "state must not be null");
        Objects.requireNonNull(attachment, "attachment must not be null");
        Objects.requireNonNull(deleteAfter, "delete after must not be null");
        Objects.requireNonNull(createdAt, "created at must not be null");
        boolean tiedToMessage = state == UploadState.CLAIMED || state == UploadState.RELEASING;
        if (tiedToMessage != (messageId != null)) {
            throw new IllegalArgumentException("a message id must be set exactly for claimed and releasing rows");
        }
        boolean advancing = state == UploadState.PENDING || state == UploadState.UPLOADED;
        if (advancing != (expiresAt != null)) {
            throw new IllegalArgumentException("an expiry must be set exactly for pending and uploaded rows");
        }
        if (ticketClosedAt == null && state != UploadState.RELEASING) {
            throw new IllegalArgumentException("only a releasing row may lack the close of its ticket");
        }
        if (ticketClosedAt != null && deleteAfter.isBefore(ticketClosedAt)) {
            throw new IllegalArgumentException("a row must never be due before its ticket is closed");
        }
    }

    /** A new ticket: usable for {@code ticketLifetime}, its file swept {@code grace} after that. */
    public static AttachmentUpload issue(
            ChannelId channelId,
            UserId ownerId,
            Attachment declared,
            Instant now,
            Duration ticketLifetime,
            Duration grace) {
        Instant expiresAt = now.plus(ticketLifetime);
        Instant ticketClosedAt = expiresAt.plus(grace);
        return new AttachmentUpload(
                channelId, ownerId, UploadState.PENDING, declared, null, expiresAt, ticketClosedAt, ticketClosedAt, now);
    }

    /**
     * A file a message is about to stop holding. It is written before the message is changed in its store; the sweeper
     * deletes the file only if, after {@code grace}, the message no longer holds it. The close of the ticket is not
     * known here: the ledger keeps the one of a row that still exists, and a row only disappears once it has passed.
     */
    public static AttachmentUpload releasing(
            ChannelId channelId,
            UserId ownerId,
            Attachment attachment,
            MessageId messageId,
            Instant now,
            Duration grace) {
        return new AttachmentUpload(
                channelId, ownerId, UploadState.RELEASING, attachment, messageId, null, now.plus(grace), null, now);
    }

    public AttachmentId id() {
        return attachment.id();
    }

    public StoredAttachment file() {
        return new StoredAttachment(channelId, attachment.id());
    }

    /** True once a pending ticket or an uploaded file can no longer move forward. Other states do not expire. */
    public boolean isExpiredAt(Instant now) {
        return expiresAt != null && !now.isBefore(expiresAt);
    }

    /** True for the states in which the file is waiting for, or going into, a message: its completion is done. */
    public boolean isCompleted() {
        return state == UploadState.UPLOADED || state == UploadState.CLAIMED;
    }
}
